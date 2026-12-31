"""HTTP 入口：解析请求、执行认证/授权顺序、调用 MarketService 并输出 JSON。

受保护接口统一遵循：验证 Bearer 令牌(401) -> 检查调用人权限(403) -> 校验参数(422/400/415) -> 处理请求。
"""

from __future__ import annotations

import json
import re
import sys
import traceback
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from typing import Any
from urllib.parse import parse_qsl, unquote

from . import validation
from .errors import ApiError, forbidden, invalid_json, invalid_request, not_found, unsupported_media_type
from .service import CONTRACT, PROJECT, SUPPORTED_ROLES, MarketService

MAX_BODY_BYTES = 1024 * 1024
ACCESS_PATH_RE = re.compile(r"^/v1/accounts/([^/]+)/access$")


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

    # ------------------------------------------------------------------ 基础工具
    def log_message(self, fmt: str, *args: Any) -> None:  # 不输出请求头/正文，避免凭据进入日志
        sys.stderr.write("[http] %s\n" % (fmt % args))
        sys.stderr.flush()

    def _send_json(self, status: int, payload: dict[str, Any], headers: dict[str, str] | None = None) -> None:
        body = json.dumps(payload, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        for key, value in (headers or {}).items():
            self.send_header(key, value)
        self.end_headers()
        if body:
            self.wfile.write(body)

    def _send_no_content(self) -> None:
        self.send_response(204)
        self.send_header("Content-Length", "0")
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

    def _query(self, raw_query: str, allowed: set[str], required: set[str] | None = None) -> dict[str, str]:
        """解析查询参数：未知参数、重复参数、缺失或空值按要求报 422。"""
        required = required or set()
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
            if key in result and result[key] == "":
                raise invalid_request(f"查询参数不能为空: {key}")
        return result

    def _authenticate(self) -> tuple[dict[str, str], str]:
        token = self._bearer_token()
        actor = self.server.service.authenticate(token)
        assert token is not None
        return actor, token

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

    def _handle(self, method: str) -> None:
        try:
            raw_path, _, raw_query = self.path.partition("?")
            self._route(method, raw_path, raw_query)
        except ApiError as error:
            self._send_api_error(error)
        except (BrokenPipeError, ConnectionResetError):
            self.close_connection = True
        except Exception:  # pragma: no cover - 兜底，避免服务进程崩溃
            traceback.print_exc()
            try:
                self._send_json(500, {"code": "INTERNAL_ERROR", "message": "服务器内部错误"})
            except OSError:
                pass

    def _route(self, method: str, path: str, raw_query: str) -> None:
        service = self.server.service

        # ---------------- 就绪与初始化
        if method == "GET" and path == "/v1/ready":
            self._query(raw_query, set())
            try:
                initialized = service.ready()
            except Exception as exc:
                raise ApiError(503, "NOT_READY", "存储尚未就绪") from exc
            self._send_json(
                200,
                {
                    "ready": True,
                    "contract": CONTRACT,
                    "project": PROJECT,
                    "initialized": initialized,
                },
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

        # ---------------- 账号相关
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
            accounts = service.list_accounts()
            self._send_json(200, {"items": accounts})
            return

        if method == "POST" and path == "/v1/auth/login":
            self._query(raw_query, set())
            raw = self._parse_json_body()
            credentials = validation.parse_login(raw)
            result = service.login(credentials["username"], credentials["password"])
            self._send_json(200, result)
            return

        if method == "POST" and path == "/v1/auth/logout":
            actor, token = self._authenticate()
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

        # ---------------- 业务记录 /v1/item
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
