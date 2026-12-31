"""HTTP 入口：实验五公共 API + 最终整合版 Web API + 静态前端。"""

from __future__ import annotations

import json
import re
import sys
import traceback
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from typing import Any
from urllib.parse import parse_qsl, unquote

from . import validation
from .errors import ApiError, invalid_json, invalid_request, not_found, unsupported_media_type
from .service import CONTRACT, PROJECT, SUPPORTED_ROLES, MarketService

MAX_BODY_BYTES = 1024 * 1024
ACCESS_PATH_RE = re.compile(r"^/v1/accounts/([^/]+)/access$")
WEB_DIR = Path(__file__).resolve().parent / "web"
STATIC_FILES = {
    "/": ("index.html", "text/html; charset=utf-8"),
    "/app.js": ("app.js", "application/javascript; charset=utf-8"),
    "/styles.css": ("styles.css", "text/css; charset=utf-8"),
}


class JsonHTTPServer(ThreadingHTTPServer):
    daemon_threads = True
    allow_reuse_address = True
    request_queue_size = 128

    def __init__(self, address: tuple[str, int], service: MarketService):
        self.service = service
        super().__init__(address, ApiHandler)


class ApiHandler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    server: JsonHTTPServer

    def log_message(self, fmt: str, *args: Any) -> None:
        sys.stderr.write("[http] %s\n" % (fmt % args))
        sys.stderr.flush()

    # ------------------------------------------------------------------ 响应与请求工具
    def _send_bytes(self, status: int, body: bytes, content_type: str, headers: dict[str, str] | None = None) -> None:
        self.send_response(status)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(body)))
        # 统一在响应后关闭连接：避免认证/权限提前拒绝时未读取的请求正文被当作下一个请求解析。
        self.send_header("Connection", "close")
        self.close_connection = True
        for key, value in (headers or {}).items():
            self.send_header(key, value)
        self.end_headers()
        if body:
            self.wfile.write(body)

    def _send_json(self, status: int, payload: dict[str, Any], headers: dict[str, str] | None = None) -> None:
        body = json.dumps(payload, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
        self._send_bytes(status, body, "application/json; charset=utf-8", headers)

    def _send_no_content(self) -> None:
        self.send_response(204)
        self.send_header("Content-Length", "0")
        self.send_header("Connection", "close")
        self.close_connection = True
        self.end_headers()

    def _send_api_error(self, error: ApiError) -> None:
        self._send_json(error.status, {"code": error.code, "message": error.message}, error.headers)

    def _bearer_token(self) -> str | None:
        header = self.headers.get("Authorization")
        if header is None:
            return None
        parts = header.strip().split()
        if len(parts) != 2 or parts[0].lower() != "bearer":
            return None
        return parts[1] or None

    def _require_json_content_type(self) -> None:
        header = self.headers.get("Content-Type")
        if not header:
            raise unsupported_media_type()
        parts = header.split(";")
        if parts[0].strip().lower() != "application/json":
            raise unsupported_media_type()
        for parameter in parts[1:]:
            if "=" not in parameter:
                continue
            key, value = parameter.split("=", 1)
            if key.strip().lower() == "charset":
                charset = value.strip().strip('"').strip("'").lower()
                if charset not in ("utf-8", "utf8"):
                    raise unsupported_media_type()

    def _read_raw_body(self) -> bytes:
        length_header = self.headers.get("Content-Length")
        if length_header is None:
            return b""
        try:
            length = int(length_header)
        except (TypeError, ValueError) as exc:
            raise invalid_json("Content-Length 无效") from exc
        if length < 0:
            raise invalid_json("Content-Length 无效")
        if length > MAX_BODY_BYTES:
            raise ApiError(413, "INVALID_REQUEST", "请求正文过大")
        raw = self.rfile.read(length)
        if len(raw) != length:
            raise invalid_json("请求正文不完整")
        return raw

    def _parse_json_body(self) -> bytes:
        self._require_json_content_type()
        return self._read_raw_body()

    def _query(self, raw_query: str, allowed: set[str], required: set[str] | None = None,
               allow_empty: set[str] | None = None) -> dict[str, str]:
        required = required or set()
        allow_empty = allow_empty or set()
        pairs = parse_qsl(raw_query, keep_blank_values=True, strict_parsing=False)
        result: dict[str, str] = {}
        for key, value in pairs:
            if key not in allowed:
                raise invalid_request(f"未知的查询参数: {key}")
            if key in result:
                raise invalid_request(f"重复的查询参数: {key}")
            result[key] = value
        for key in required:
            if key not in result or result[key] == "":
                raise invalid_request(f"缺少或为空的查询参数: {key}")
        for key in allowed:
            if key in result and result[key] == "" and key not in allow_empty:
                raise invalid_request(f"查询参数不能为空: {key}")
        return result

    def _int_query(self, query: dict[str, str], key: str, minimum: int, maximum: int) -> int | None:
        if key not in query:
            return None
        try:
            value = int(query[key])
        except ValueError as exc:
            raise invalid_request(f"{key} 必须是整数") from exc
        if value < minimum or value > maximum:
            raise invalid_request(f"{key} 超出范围")
        return value

    def _authenticate(self) -> tuple[dict[str, str], str]:
        token = self._bearer_token()
        actor = self.server.service.authenticate(token)
        assert token is not None
        return actor, token

    def _optional_actor(self) -> dict[str, str] | None:
        token = self._bearer_token()
        if not token:
            return None
        try:
            return self.server.service.authenticate(token)
        except ApiError:
            return None

    # ------------------------------------------------------------------ 分发
    def do_GET(self) -> None:
        self._handle("GET")

    def do_POST(self) -> None:
        self._handle("POST")

    def do_PUT(self) -> None:
        self._handle("PUT")

    def do_PATCH(self) -> None:
        self._handle("PATCH")

    def do_DELETE(self) -> None:
        self._handle("DELETE")

    def do_HEAD(self) -> None:
        self._handle("HEAD")

    def _handle(self, method: str) -> None:
        try:
            raw_path, _, raw_query = self.path.partition("?")
            if method in ("GET", "HEAD") and raw_path in STATIC_FILES:
                self._serve_static(raw_path, method == "HEAD")
                return
            if method == "GET" and raw_path == "/favicon.ico":
                self.send_response(204)
                self.send_header("Content-Length", "0")
                self.send_header("Connection", "close")
                self.close_connection = True
                self.end_headers()
                return
            if raw_path.startswith("/api/"):
                self._route_api(method, raw_path, raw_query)
                return
            self._route_legacy(method, raw_path, raw_query)
        except ApiError as error:
            self._send_api_error(error)
        except (BrokenPipeError, ConnectionResetError):
            self.close_connection = True
        except Exception:
            traceback.print_exc()
            try:
                self._send_json(500, {"code": "INTERNAL_ERROR", "message": "服务器内部错误"})
            except OSError:
                pass

    def _serve_static(self, path: str, head_only: bool) -> None:
        filename, content_type = STATIC_FILES[path]
        file_path = WEB_DIR / filename
        if not file_path.is_file():
            raise not_found("静态页面不存在")
        body = file_path.read_bytes()
        if head_only:
            self.send_response(200)
            self.send_header("Content-Type", content_type)
            self.send_header("Content-Length", str(len(body)))
            self.send_header("Connection", "close")
            self.close_connection = True
            self.end_headers()
            return
        self._send_bytes(200, body, content_type, {"Cache-Control": "no-cache"})

    # ------------------------------------------------------------------ 实验五公共 API（保持兼容）
    def _route_legacy(self, method: str, path: str, raw_query: str) -> None:
        service = self.server.service

        if method == "GET" and path == "/v1/ready":
            self._query(raw_query, set())
            try:
                initialized = service.ready()
            except Exception as exc:
                raise ApiError(503, "NOT_READY", "存储尚未就绪") from exc
            self._send_json(
                200,
                {"ready": True, "contract": CONTRACT, "project": PROJECT, "initialized": initialized},
            )
            return

        if method == "POST" and path == "/v1/bootstrap":
            supplied = self._bearer_token()
            service.verify_bootstrap_token(supplied)
            self._query(raw_query, set())
            raw = self._parse_json_body()
            credentials = validation.parse_login(raw)
            account = service.bootstrap_admin(credentials["username"], credentials["password"])
            self._send_json(201, account)
            return

        if method == "POST" and path == "/v1/accounts":
            self._query(raw_query, set())
            raw = self._parse_json_body()
            fields = validation.parse_register(raw)
            account = service.register_account(fields["username"], fields["password"], fields["displayName"])
            self._send_json(201, account)
            return

        if method == "GET" and path == "/v1/accounts":
            actor, _ = self._authenticate()
            service.require_admin(actor)
            self._query(raw_query, set())
            self._send_json(200, {"items": service.list_accounts()})
            return

        if method == "POST" and path == "/v1/auth/login":
            self._query(raw_query, set())
            raw = self._parse_json_body()
            credentials = validation.parse_login(raw)
            result = service.login(credentials["username"], credentials["password"])
            self._send_json(200, result)
            return

        if method == "POST" and path == "/v1/auth/logout":
            _actor, token = self._authenticate()
            self._query(raw_query, set())
            service.logout(token)
            self._send_no_content()
            return

        if method == "GET" and path == "/v1/me":
            actor, _ = self._authenticate()
            self._query(raw_query, set())
            self._send_json(200, actor)
            return

        match = ACCESS_PATH_RE.fullmatch(path)
        if match and method == "PUT":
            actor, _ = self._authenticate()
            service.require_admin(actor)
            target_id = unquote(match.group(1))
            if not validation.valid_account_id(target_id):
                raise invalid_request("accountId 格式不符合约定")
            self._query(raw_query, set())
            raw = self._parse_json_body()
            fields = validation.parse_access_update(raw, set(SUPPORTED_ROLES))
            account = service.update_account_access(actor, target_id, fields["role"], fields["status"])
            self._send_json(200, account)
            return

        if path == "/v1/item":
            if method == "GET":
                actor, _ = self._authenticate()
                service.require_reader(actor)
                query = self._query(raw_query, {"id"})
                if "id" in query:
                    if not validation.valid_item_id(query["id"]):
                        raise invalid_request("id 格式不符合约定")
                    self._send_json(200, service.get_product(actor, query["id"]))
                else:
                    self._send_json(200, service.list_products(actor))
                return
            if method == "POST":
                actor, _ = self._authenticate()
                service.require_admin(actor)
                self._query(raw_query, set())
                raw = self._parse_json_body()
                value = validation.parse_item_input(raw)
                item_id = service.create_product(actor, value)
                self._send_json(201, {"id": item_id})
                return
            if method == "PATCH":
                actor, _ = self._authenticate()
                service.require_admin(actor)
                query = self._query(raw_query, {"id"}, {"id"})
                if not validation.valid_item_id(query["id"]):
                    raise invalid_request("id 格式不符合约定")
                raw = self._parse_json_body()
                value = validation.parse_item_input(raw)
                self._send_json(200, service.update_product(actor, query["id"], value))
                return
            if method == "DELETE":
                actor, _ = self._authenticate()
                service.require_admin(actor)
                query = self._query(raw_query, {"id"}, {"id"})
                if not validation.valid_item_id(query["id"]):
                    raise invalid_request("id 格式不符合约定")
                service.delete_product(actor, query["id"])
                self._send_no_content()
                return

        raise not_found("接口不存在")

    # ------------------------------------------------------------------ 最终整合版 Web API
    def _route_api(self, method: str, path: str, raw_query: str) -> None:
        service = self.server.service
        parts = [unquote(part) for part in path.strip("/").split("/")]

        def check_id(value: str, label: str = "id") -> str:
            if not validation.valid_item_id(value):
                raise invalid_request(f"{label} 格式不符合约定")
            return value

        # 元数据
        if method == "GET" and parts == ["api", "meta"]:
            self._query(raw_query, set())
            self._send_json(
                200,
                {
                    "project": PROJECT,
                    "categories": validation.CATEGORIES,
                    "conditions": validation.CONDITIONS,
                    "campuses": validation.CAMPUSES,
                    "reportReasons": validation.REPORT_REASONS,
                },
            )
            return

        # 公开商品列表/搜索
        if method == "GET" and parts == ["api", "products"]:
            query = self._query(
                raw_query,
                {"keyword", "category", "campus", "condition", "minPrice", "maxPrice", "sort", "page", "pageSize"},
                allow_empty={"keyword", "category", "campus", "condition"},
            )
            min_price = self._int_query(query, "minPrice", 0, 1_000_000)
            max_price = self._int_query(query, "maxPrice", 0, 1_000_000)
            if min_price is not None and max_price is not None and min_price > max_price:
                raise invalid_request("minPrice 不能大于 maxPrice")
            sort = query.get("sort", "newest")
            if sort not in ("newest", "price_asc", "price_desc"):
                raise invalid_request("sort 取值不符合约定")
            page = self._int_query(query, "page", 1, 100000) or 1
            page_size = self._int_query(query, "pageSize", 1, 50) or 12
            filters = {
                "keyword": query.get("keyword", "").strip()[:100],
                "category": query.get("category", ""),
                "campus": query.get("campus", ""),
                "condition": query.get("condition", ""),
                "minPrice": min_price,
                "maxPrice": max_price,
                "sort": sort,
                "page": page,
                "pageSize": page_size,
            }
            self._send_json(200, service.search_products(filters))
            return

        # 商品详情
        if len(parts) == 3 and parts[:2] == ["api", "products"] and method == "GET":
            product_id = check_id(parts[2], "productId")
            self._query(raw_query, set())
            actor = self._optional_actor()
            self._send_json(200, service.get_public_product(actor, product_id))
            return

        # 卖家创建商品
        if method == "POST" and parts == ["api", "products"]:
            actor, _ = self._authenticate()
            service.require_seller(actor)
            self._query(raw_query, set())
            raw = self._parse_json_body()
            fields = validation.parse_product_create(raw)
            self._send_json(201, service.create_seller_product(actor, fields))
            return

        # 卖家修改商品
        if len(parts) == 3 and parts[:2] == ["api", "products"] and method == "PATCH":
            actor, _ = self._authenticate()
            service.require_seller(actor)
            product_id = check_id(parts[2], "productId")
            self._query(raw_query, set())
            raw = self._parse_json_body()
            changes = validation.parse_product_update(raw)
            self._send_json(200, service.update_seller_product(actor, product_id, changes))
            return

        # 卖家删除草稿/驳回商品
        if len(parts) == 3 and parts[:2] == ["api", "products"] and method == "DELETE":
            actor, _ = self._authenticate()
            service.require_seller(actor)
            product_id = check_id(parts[2], "productId")
            self._query(raw_query, set())
            service.delete_seller_product(actor, product_id)
            self._send_no_content()
            return

        # 卖家提交审核 / 下架
        if len(parts) == 4 and parts[:2] == ["api", "products"] and method == "POST":
            product_id = check_id(parts[2], "productId")
            action = parts[3]
            if action == "submit":
                actor, _ = self._authenticate()
                service.require_seller(actor)
                self._query(raw_query, set())
                self._send_json(200, service.submit_seller_product(actor, product_id))
                return
            if action == "withdraw":
                actor, _ = self._authenticate()
                service.require_seller(actor)
                self._query(raw_query, set())
                self._send_json(200, service.withdraw_seller_product(actor, product_id))
                return
            if action == "reservations":
                actor, _ = self._authenticate()
                service.require_buyer(actor)
                self._query(raw_query, set())
                raw = self._parse_json_body()
                note = validation.parse_reservation_create(raw)
                self._send_json(201, service.create_reservation(actor, product_id, note))
                return
            if action == "reports":
                actor, _ = self._authenticate()
                self._query(raw_query, set())
                raw = self._parse_json_body()
                fields = validation.parse_report_create(raw)
                self._send_json(201, service.create_report(actor, product_id, fields["reason"], fields["detail"]))
                return

        # 卖家工作台
        if method == "GET" and parts == ["api", "seller", "products"]:
            actor, _ = self._authenticate()
            service.require_seller(actor)
            self._query(raw_query, set())
            self._send_json(200, service.list_seller_products(actor))
            return
        if method == "GET" and parts == ["api", "seller", "stats"]:
            actor, _ = self._authenticate()
            service.require_seller(actor)
            self._query(raw_query, set())
            self._send_json(200, service.seller_stats(actor))
            return

        # 预约列表
        if method == "GET" and parts == ["api", "reservations"]:
            actor, _ = self._authenticate()
            self._query(raw_query, set())
            self._send_json(200, service.list_reservations(actor))
            return

        # 预约动作
        if len(parts) == 4 and parts[:2] == ["api", "reservations"] and method == "POST":
            reservation_id = check_id(parts[2], "reservationId")
            action = parts[3]
            if action == "confirm":
                actor, _ = self._authenticate()
                service.require_seller(actor)
                self._query(raw_query, set())
                self._send_json(200, service.confirm_reservation(actor, reservation_id))
                return
            if action == "reject":
                actor, _ = self._authenticate()
                service.require_seller(actor)
                self._query(raw_query, set())
                raw = self._parse_json_body()
                fields = validation.parse_action_reason(raw, {"reason"})
                self._send_json(200, service.reject_reservation(actor, reservation_id, fields.get("reason", "")))
                return
            if action == "cancel":
                actor, _ = self._authenticate()
                self._query(raw_query, set())
                raw = self._parse_json_body()
                fields = validation.parse_action_reason(raw, {"reason"})
                self._send_json(200, service.cancel_reservation(actor, reservation_id, fields.get("reason", "")))
                return
            if action == "complete":
                actor, _ = self._authenticate()
                service.require_buyer(actor)
                self._query(raw_query, set())
                self._send_json(200, service.complete_reservation(actor, reservation_id))
                return

        # 举报列表与处理
        if method == "GET" and parts == ["api", "reports"]:
            actor, _ = self._authenticate()
            service.require_admin(actor)
            query = self._query(raw_query, {"status"}, allow_empty={"status"})
            self._send_json(200, service.list_reports(actor, query.get("status", "") or None))
            return
        if len(parts) == 4 and parts[:2] == ["api", "reports"] and parts[3] == "handle" and method == "POST":
            actor, _ = self._authenticate()
            service.require_admin(actor)
            report_id = check_id(parts[2], "reportId")
            self._query(raw_query, set())
            raw = self._parse_json_body()
            fields = validation.parse_report_handle(raw)
            self._send_json(200, service.handle_report(actor, report_id, fields["action"], fields["note"]))
            return

        # 通知
        if method == "GET" and parts == ["api", "notifications"]:
            actor, _ = self._authenticate()
            self._query(raw_query, set())
            self._send_json(200, service.list_notifications(actor))
            return
        if method == "POST" and parts == ["api", "notifications", "read-all"]:
            actor, _ = self._authenticate()
            self._query(raw_query, set())
            self._send_json(200, service.mark_all_notifications_read(actor))
            return
        if len(parts) == 4 and parts[:2] == ["api", "notifications"] and parts[3] == "read" and method == "POST":
            actor, _ = self._authenticate()
            notification_id = check_id(parts[2], "notificationId")
            self._query(raw_query, set())
            self._send_json(200, service.mark_notification_read(actor, notification_id))
            return

        # 管理员
        if method == "GET" and parts == ["api", "admin", "stats"]:
            actor, _ = self._authenticate()
            service.require_admin(actor)
            self._query(raw_query, set())
            self._send_json(200, service.admin_stats(actor))
            return
        if method == "GET" and parts == ["api", "admin", "products"]:
            actor, _ = self._authenticate()
            service.require_admin(actor)
            query = self._query(raw_query, {"status"}, allow_empty={"status"})
            self._send_json(200, service.list_admin_products(actor, query.get("status", "") or None))
            return
        if len(parts) == 5 and parts[:3] == ["api", "admin", "products"] and parts[4] == "review" and method == "POST":
            actor, _ = self._authenticate()
            service.require_admin(actor)
            product_id = check_id(parts[3], "productId")
            self._query(raw_query, set())
            raw = self._parse_json_body()
            fields = validation.parse_review_decision(raw)
            self._send_json(
                200, service.review_product(actor, product_id, fields["decision"], fields["reason"])
            )
            return
        if method == "GET" and parts == ["api", "admin", "logs"]:
            actor, _ = self._authenticate()
            service.require_admin(actor)
            query = self._query(
                raw_query, {"keyword", "action", "page", "pageSize"}, allow_empty={"keyword", "action"}
            )
            page = self._int_query(query, "page", 1, 100000) or 1
            page_size = self._int_query(query, "pageSize", 1, 100) or 20
            filters = {
                "keyword": query.get("keyword", "").strip()[:100],
                "action": query.get("action", ""),
                "page": page,
                "pageSize": page_size,
            }
            self._send_json(200, service.list_logs(actor, filters))
            return

        raise not_found("接口不存在")
