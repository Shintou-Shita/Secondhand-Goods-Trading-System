"""拾光集市应用服务层（实验五公共 API + 最终整合版业务逻辑）。

HTTP 入口（app.http_api）与命令行入口（app.cli）共用这里的业务方法。
"""

from __future__ import annotations

import secrets
import sqlite3
from datetime import datetime, timezone
from typing import Any

from . import security
from .db import Database
from .errors import ApiError, forbidden, invalid_request, not_found, unauthenticated

PROJECT = "market"
CONTRACT = "common-v1"
DEFAULT_ROLE = "buyer"
SUPPORTED_ROLES = frozenset({"buyer", "seller", "admin"})
ADMIN_DISPLAY_NAME = "课程业务管理员"

# 商品状态（与实验二/三状态机一致的中文业务状态）
PRODUCT_DRAFT = "草稿"
PRODUCT_PENDING = "待审核"
PRODUCT_REJECTED = "审核未通过"
PRODUCT_ON_SALE = "已发布"
PRODUCT_RESERVED = "已预约"
PRODUCT_SOLD = "已售出"
PRODUCT_OFF_SHELF = "已下架"
PRODUCT_VIOLATION = "违规下架"

# 预约状态
RES_PENDING = "待确认"
RES_CONFIRMED = "已确认"
RES_COMPLETED = "已完成"
RES_CANCELLED = "已取消"

# 举报状态
REPORT_PENDING = "待处理"
REPORT_DISMISSED = "已驳回"
REPORT_VIOLATION = "已确认违规"
ACTIVE_RESERVATION_STATUSES = (RES_PENDING, RES_CONFIRMED)


def _now() -> str:
    return datetime.now(timezone.utc).isoformat(timespec="seconds")


def _public_account(row: sqlite3.Row | dict[str, Any]) -> dict[str, str]:
    keys = row.keys()
    return {
        "id": row["id"],
        "username": row["username"],
        "displayName": row["display_name"] if "display_name" in keys else row["displayName"],
        "role": row["role"],
        "status": row["status"],
    }


def _new_account_id() -> str:
    return "u" + secrets.token_hex(8)


def _account_id_from_row(row: sqlite3.Row | dict[str, Any]) -> str:
    return row["id"]


def _product_dto(row: sqlite3.Row | dict[str, Any]) -> dict[str, Any]:
    keys = row.keys()
    return {
        "id": row["id"],
        "value": int(row["value"]),
        "title": row["title"],
        "description": row["description"],
        "category": row["category"],
        "condition": row["condition"],
        "campus": row["campus"],
        "sellerId": row["seller_id"],
        "sellerName": row["seller_name"] if "seller_name" in keys else "",
        "status": row["status"],
        "rejectReason": row["reject_reason"],
        "createdAt": row["created_at"],
        "updatedAt": row["updated_at"] or row["created_at"],
        "soldAt": row["sold_at"],
        "violation": bool(row["violation"]),
        "source": row["source"],
    }


class MarketService:
    def __init__(self, database: Database, bootstrap_token: str | None = None):
        self.db = database
        self.bootstrap_token = bootstrap_token or ""
        self.db.initialize()

    # ------------------------------------------------------------------ 事务内辅助操作
    @staticmethod
    def _log(conn: sqlite3.Connection, actor: dict[str, str] | None, action: str,
             target_type: str, target_id: str, detail: str = "") -> None:
        cursor = conn.execute(
            "INSERT INTO operation_logs (actor_id, actor_name, action, target_type, target_id, detail, created_at) "
            "VALUES (?, ?, ?, ?, ?, ?, ?)",
            (
                actor["id"] if actor else None,
                actor["displayName"] if actor else "系统",
                action,
                target_type,
                target_id,
                detail,
                _now(),
            ),
        )
        seq = cursor.lastrowid
        conn.execute("UPDATE operation_logs SET id = ? WHERE seq = ?", (f"L{seq}", seq))

    @staticmethod
    def _notify(conn: sqlite3.Connection, user_id: str, ntype: str, title: str,
                body: str, link: str = "", event_key: str | None = None) -> None:
        if event_key:
            exists = conn.execute(
                "SELECT 1 FROM notifications WHERE event_key = ?", (event_key,)
            ).fetchone()
            if exists:
                return
        cursor = conn.execute(
            "INSERT INTO notifications (user_id, type, title, body, link, event_key, created_at) "
            "VALUES (?, ?, ?, ?, ?, ?, ?)",
            (user_id, ntype, title, body, link, event_key, _now()),
        )
        seq = cursor.lastrowid
        conn.execute("UPDATE notifications SET id = ? WHERE seq = ?", (f"N{seq}", seq))

    @staticmethod
    def _product_row(conn: sqlite3.Connection, product_id: str) -> sqlite3.Row | None:
        return conn.execute(
            "SELECT p.*, a.display_name AS seller_name FROM products p "
            "LEFT JOIN accounts a ON a.id = p.seller_id WHERE p.id = ?",
            (product_id,),
        ).fetchone()

    @staticmethod
    def _reservation_row(conn: sqlite3.Connection, reservation_id: str) -> sqlite3.Row | None:
        return conn.execute(
            "SELECT r.*, p.title AS product_title, p.value AS product_value, p.status AS product_status, "
            "b.display_name AS buyer_name, s.display_name AS seller_name "
            "FROM reservations r JOIN products p ON p.id = r.product_id "
            "JOIN accounts b ON b.id = r.buyer_id JOIN accounts s ON s.id = r.seller_id "
            "WHERE r.id = ?",
            (reservation_id,),
        ).fetchone()

    @staticmethod
    def _report_row(conn: sqlite3.Connection, report_id: str) -> sqlite3.Row | None:
        return conn.execute(
            "SELECT rp.*, p.title AS product_title, p.status AS product_status, "
            "a.display_name AS reporter_name, h.display_name AS handler_name "
            "FROM reports rp JOIN products p ON p.id = rp.product_id "
            "JOIN accounts a ON a.id = rp.reporter_id "
            "LEFT JOIN accounts h ON h.id = rp.handler_id WHERE rp.id = ?",
            (report_id,),
        ).fetchone()

    @staticmethod
    def _reservation_dto(row: sqlite3.Row | dict[str, Any]) -> dict[str, Any]:
        keys = row.keys()
        return {
            "id": row["id"],
            "productId": row["product_id"],
            "productTitle": row["product_title"] if "product_title" in keys else "",
            "productValue": int(row["product_value"]) if "product_value" in keys else 0,
            "productStatus": row["product_status"] if "product_status" in keys else "",
            "buyerId": row["buyer_id"],
            "buyerName": row["buyer_name"] if "buyer_name" in keys else "",
            "sellerId": row["seller_id"],
            "sellerName": row["seller_name"] if "seller_name" in keys else "",
            "status": row["status"],
            "note": row["note"],
            "cancelReason": row["cancel_reason"],
            "createdAt": row["created_at"],
            "updatedAt": row["updated_at"],
        }

    @staticmethod
    def _report_dto(row: sqlite3.Row | dict[str, Any]) -> dict[str, Any]:
        keys = row.keys()
        return {
            "id": row["id"],
            "productId": row["product_id"],
            "productTitle": row["product_title"] if "product_title" in keys else "",
            "productStatus": row["product_status"] if "product_status" in keys else "",
            "reporterId": row["reporter_id"],
            "reporterName": row["reporter_name"] if "reporter_name" in keys else "",
            "reason": row["reason"],
            "detail": row["detail"],
            "status": row["status"],
            "handlerId": row["handler_id"],
            "handlerName": row["handler_name"] if "handler_name" in keys else None,
            "handleNote": row["handle_note"],
            "createdAt": row["created_at"],
            "handledAt": row["handled_at"],
        }

    @staticmethod
    def _notification_dto(row: sqlite3.Row | dict[str, Any]) -> dict[str, Any]:
        return {
            "id": row["id"],
            "type": row["type"],
            "title": row["title"],
            "body": row["body"],
            "link": row["link"],
            "isRead": bool(row["is_read"]),
            "createdAt": row["created_at"],
        }

    @staticmethod
    def _log_dto(row: sqlite3.Row) -> dict[str, Any]:
        return {
            "id": row["id"],
            "actorId": row["actor_id"],
            "actorName": row["actor_name"],
            "action": row["action"],
            "targetType": row["target_type"],
            "targetId": row["target_id"],
            "detail": row["detail"],
            "createdAt": row["created_at"],
        }

    # ------------------------------------------------------------------ 就绪与初始化（实验五约定）
    def ready(self) -> bool:
        conn = self.db.connect()
        try:
            row = conn.execute("SELECT value FROM meta WHERE key = 'initialized'").fetchone()
            if row is not None and row["value"] == "1":
                return True
            count = conn.execute("SELECT COUNT(*) AS c FROM accounts").fetchone()["c"]
            return count > 0
        finally:
            conn.close()

    def verify_bootstrap_token(self, supplied: str | None) -> None:
        if not security.constant_time_equals(supplied, self.bootstrap_token):
            raise unauthenticated("缺少或错误的初始化令牌")

    def bootstrap_admin(self, username: str, password: str) -> dict[str, str]:
        password_hash = security.hash_password(password)

        def operation(conn: sqlite3.Connection) -> dict[str, str]:
            marker = conn.execute("SELECT value FROM meta WHERE key = 'initialized'").fetchone()
            count = conn.execute("SELECT COUNT(*) AS c FROM accounts").fetchone()["c"]
            if (marker is not None and marker["value"] == "1") or count > 0:
                raise ApiError(409, "ALREADY_INITIALIZED", "服务已完成初始化")
            account_id = _new_account_id()
            now = _now()
            conn.execute(
                "INSERT INTO accounts (id, username, display_name, role, status, password_hash, is_initial, created_at) "
                "VALUES (?, ?, ?, 'admin', 'active', ?, 1, ?)",
                (account_id, username, ADMIN_DISPLAY_NAME, password_hash, now),
            )
            conn.execute(
                "INSERT INTO meta (key, value) VALUES ('initialized', '1') "
                "ON CONFLICT(key) DO UPDATE SET value = '1'"
            )
            conn.execute(
                "INSERT INTO meta (key, value) VALUES ('initial_admin_id', ?) "
                "ON CONFLICT(key) DO UPDATE SET value = excluded.value",
                (account_id,),
            )
            return {
                "id": account_id,
                "username": username,
                "displayName": ADMIN_DISPLAY_NAME,
                "role": "admin",
                "status": "active",
            }

        return self.db.with_write_transaction(operation)

    # ------------------------------------------------------------------ 账号（实验五约定 + 整合）
    def register_account(self, username: str, password: str, display_name: str | None = None) -> dict[str, str]:
        password_hash = security.hash_password(password)
        final_display_name = username if display_name is None else display_name

        def operation(conn: sqlite3.Connection) -> dict[str, str]:
            marker = conn.execute("SELECT value FROM meta WHERE key = 'initialized'").fetchone()
            if marker is None or marker["value"] != "1":
                raise ApiError(409, "NOT_INITIALIZED", "服务尚未初始化")
            account_id = _new_account_id()
            try:
                conn.execute(
                    "INSERT INTO accounts (id, username, display_name, role, status, password_hash, is_initial, created_at) "
                    "VALUES (?, ?, ?, ?, 'active', ?, 0, ?)",
                    (account_id, username, final_display_name, DEFAULT_ROLE, password_hash, _now()),
                )
            except sqlite3.IntegrityError as exc:
                raise ApiError(409, "USERNAME_TAKEN", "用户名已被占用") from exc
            self._log(conn, None, "注册账号", "账号", account_id, f"username={username}, role={DEFAULT_ROLE}")
            return {
                "id": account_id,
                "username": username,
                "displayName": final_display_name,
                "role": DEFAULT_ROLE,
                "status": "active",
            }

        return self.db.with_write_transaction(operation)

    def login(self, username: str, password: str) -> dict[str, Any]:
        conn = self.db.connect()
        try:
            row = conn.execute("SELECT * FROM accounts WHERE username = ?", (username,)).fetchone()
        finally:
            conn.close()
        if row is None:
            security.verify_dummy(password)
            valid = False
        else:
            valid = security.verify_password(password, row["password_hash"])
        if row is None or not valid or row["status"] != "active":
            raise ApiError(
                401,
                "INVALID_CREDENTIALS",
                "用户名、密码错误或账号已停用",
                {"WWW-Authenticate": 'CourseLogin realm="common-v1"'},
            )
        account = _public_account(row)

        def operation(tx: sqlite3.Connection) -> str:
            for _ in range(5):
                token = security.generate_access_token()
                try:
                    tx.execute(
                        "INSERT INTO sessions (token_hash, account_id, created_at) VALUES (?, ?, ?)",
                        (security.hash_token(token), account["id"], _now()),
                    )
                    return token
                except sqlite3.IntegrityError:
                    continue
            raise RuntimeError("无法生成唯一令牌")

        token = self.db.with_write_transaction(operation)
        return {"accessToken": token, "tokenType": "Bearer", "user": account}

    def authenticate(self, token: str | None) -> dict[str, str]:
        if not token:
            raise unauthenticated()
        conn = self.db.connect()
        try:
            row = conn.execute(
                "SELECT a.id, a.username, a.display_name, a.role, a.status "
                "FROM sessions s JOIN accounts a ON a.id = s.account_id "
                "WHERE s.token_hash = ? AND a.status = 'active'",
                (security.hash_token(token),),
            ).fetchone()
        finally:
            conn.close()
        if row is None:
            raise unauthenticated()
        return _public_account(row)

    def logout(self, token: str) -> None:
        def operation(conn: sqlite3.Connection) -> None:
            conn.execute("DELETE FROM sessions WHERE token_hash = ?", (security.hash_token(token),))

        self.db.with_write_transaction(operation)

    def require_admin(self, actor: dict[str, str]) -> None:
        if actor["role"] != "admin":
            raise forbidden()

    def require_reader(self, actor: dict[str, str]) -> None:
        if actor["role"] not in ("admin", DEFAULT_ROLE, "seller"):
            raise forbidden()

    def require_seller(self, actor: dict[str, str]) -> None:
        if actor["role"] != "seller":
            raise forbidden("仅卖家账号可以执行该操作")

    def require_buyer(self, actor: dict[str, str]) -> None:
        if actor["role"] != "buyer":
            raise forbidden("仅买家账号可以执行该操作")

    def list_accounts(self) -> list[dict[str, str]]:
        conn = self.db.connect()
        try:
            rows = conn.execute(
                "SELECT id, username, display_name, role, status FROM accounts ORDER BY id COLLATE BINARY ASC"
            ).fetchall()
        finally:
            conn.close()
        return [_public_account(row) for row in rows]

    def update_account_access(self, actor: dict[str, str], target_id: str, role: str, status: str) -> dict[str, str]:
        self.require_admin(actor)
        if role not in SUPPORTED_ROLES:
            raise invalid_request("当前项目不支持该角色")

        def operation(conn: sqlite3.Connection) -> dict[str, str]:
            row = conn.execute("SELECT * FROM accounts WHERE id = ?", (target_id,)).fetchone()
            if row is None:
                raise not_found("目标账号不存在")
            if row["id"] == actor["id"] or row["is_initial"] == 1:
                raise forbidden("不允许修改本人或初始业务管理员")
            if row["role"] == role and row["status"] == status:
                return _public_account(row)
            conn.execute(
                "UPDATE accounts SET role = ?, status = ? WHERE id = ?",
                (role, status, target_id),
            )
            conn.execute("DELETE FROM sessions WHERE account_id = ?", (target_id,))
            detail = f"role: {row['role']}->{role}, status: {row['status']}->{status}"
            if status == "disabled":
                # 停用卖家时级联下架其待审核/已发布/已预约商品并取消有效预约。
                products = conn.execute(
                    "SELECT id, title FROM products WHERE seller_id = ? AND status IN (?, ?, ?)",
                    (target_id, PRODUCT_PENDING, PRODUCT_ON_SALE, PRODUCT_RESERVED),
                ).fetchall()
                for p in products:
                    active = conn.execute(
                        "SELECT id, buyer_id FROM reservations WHERE product_id = ? AND status IN (?, ?)",
                        (p["id"], RES_PENDING, RES_CONFIRMED),
                    ).fetchall()
                    for res in active:
                        conn.execute(
                            "UPDATE reservations SET status = ?, cancel_reason = ?, updated_at = ? WHERE id = ?",
                            (RES_CANCELLED, "卖家账号停用", _now(), res["id"]),
                        )
                        self._notify(
                            conn, res["buyer_id"], "预约取消", "预约已取消",
                            f"商品《{p['title']}》的卖家账号已停用，相关预约已取消。",
                            event_key=f"res-cancel-{res['id']}",
                        )
                    conn.execute(
                        "UPDATE products SET status = ?, violation = 1, updated_at = ? WHERE id = ?",
                        (PRODUCT_VIOLATION, _now(), p["id"]),
                    )
                    self._log(conn, actor, "违规下架商品", "商品", p["id"], f"卖家停用级联：{p['title']}")
                if products:
                    self._notify(
                        conn, target_id, "账号停用", "账号已被停用",
                        "您的账号已被管理员停用，相关在售商品已下架。",
                        event_key=f"account-disabled-{target_id}-{_now()}",
                    )
            self._log(conn, actor, "更新账号权限", "账号", target_id, detail)
            updated = conn.execute(
                "SELECT id, username, display_name, role, status FROM accounts WHERE id = ?",
                (target_id,),
            ).fetchone()
            return _public_account(updated)

        return self.db.with_write_transaction(operation)

    # ------------------------------------------------------------------ 实验五业务记录 /v1/item
    def create_product(self, actor: dict[str, str], value: int) -> str:
        """实验五契约：新增加一条默认商品记录（value=标价，单位分）。"""
        self.require_admin(actor)

        def operation(conn: sqlite3.Connection) -> str:
            now = _now()
            cursor = conn.execute(
                "INSERT INTO products (value, title, category, description, seller_id, status, created_at, "
                "condition, campus, updated_at, source) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'api')",
                (
                    value,
                    "默认商品",
                    "其他",
                    "由 HTTP API 创建的默认商品",
                    actor["id"],
                    PRODUCT_ON_SALE,
                    now,
                    "轻微使用痕迹",
                    "鼓楼校区",
                    now,
                ),
            )
            seq = cursor.lastrowid
            item_id = f"I{seq}"
            conn.execute("UPDATE products SET id = ?, title = ? WHERE seq = ?", (item_id, f"默认商品 {seq}", seq))
            return item_id

        return self.db.with_write_transaction(operation)

    def list_products(self, actor: dict[str, str]) -> dict[str, Any]:
        self.require_reader(actor)
        conn = self.db.connect()
        try:
            rows = conn.execute(
                "SELECT id, value FROM products WHERE source = 'api' ORDER BY seq ASC"
            ).fetchall()
        finally:
            conn.close()
        return {"items": [{"id": row["id"], "value": int(row["value"])} for row in rows]}

    def get_product(self, actor: dict[str, str], item_id: str) -> dict[str, Any]:
        self.require_reader(actor)
        conn = self.db.connect()
        try:
            row = conn.execute(
                "SELECT id, value FROM products WHERE id = ? AND source = 'api'", (item_id,)
            ).fetchone()
        finally:
            conn.close()
        if row is None:
            raise not_found("指定的业务记录不存在或已删除")
        return {"id": row["id"], "value": int(row["value"])}

    def update_product(self, actor: dict[str, str], item_id: str, value: int) -> dict[str, Any]:
        self.require_admin(actor)

        def operation(conn: sqlite3.Connection) -> dict[str, Any]:
            row = conn.execute(
                "SELECT id FROM products WHERE id = ? AND source = 'api'", (item_id,)
            ).fetchone()
            if row is None:
                raise not_found("指定的业务记录不存在或已删除")
            conn.execute("UPDATE products SET value = ?, updated_at = ? WHERE id = ?", (value, _now(), item_id))
            return {"id": item_id, "value": int(value)}

        return self.db.with_write_transaction(operation)

    def delete_product(self, actor: dict[str, str], item_id: str) -> None:
        self.require_admin(actor)

        def operation(conn: sqlite3.Connection) -> None:
            row = conn.execute(
                "SELECT id FROM products WHERE id = ? AND source = 'api'", (item_id,)
            ).fetchone()
            if row is None:
                raise not_found("指定的业务记录不存在或已删除")
            conn.execute("DELETE FROM products WHERE id = ?", (item_id,))

        self.db.with_write_transaction(operation)

    # ------------------------------------------------------------------ 商品市场（Web 整合版）
    def search_products(self, filters: dict[str, Any]) -> dict[str, Any]:
        where = ["p.status = ?", "p.source = 'web'"]
        params: list[Any] = [PRODUCT_ON_SALE]
        if filters.get("keyword"):
            keyword = "%" + filters["keyword"].replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
            where.append("(p.title LIKE ? ESCAPE '\\' OR p.description LIKE ? ESCAPE '\\')")
            params.extend([keyword, keyword])
        if filters.get("category"):
            where.append("p.category = ?")
            params.append(filters["category"])
        if filters.get("campus"):
            where.append("p.campus = ?")
            params.append(filters["campus"])
        if filters.get("condition"):
            where.append("p.condition = ?")
            params.append(filters["condition"])
        if filters.get("minPrice") is not None:
            where.append("p.value >= ?")
            params.append(filters["minPrice"])
        if filters.get("maxPrice") is not None:
            where.append("p.value <= ?")
            params.append(filters["maxPrice"])
        order = {
            "newest": "p.seq DESC",
            "price_asc": "p.value ASC, p.seq DESC",
            "price_desc": "p.value DESC, p.seq DESC",
        }.get(filters.get("sort", "newest"), "p.seq DESC")
        page = filters.get("page", 1)
        page_size = filters.get("pageSize", 12)
        offset = (page - 1) * page_size
        where_sql = " AND ".join(where)
        conn = self.db.connect()
        try:
            total = conn.execute(
                f"SELECT COUNT(*) AS c FROM products p WHERE {where_sql}", params
            ).fetchone()["c"]
            rows = conn.execute(
                "SELECT p.*, a.display_name AS seller_name FROM products p "
                f"LEFT JOIN accounts a ON a.id = p.seller_id WHERE {where_sql} "
                f"ORDER BY {order} LIMIT ? OFFSET ?",
                (*params, page_size, offset),
            ).fetchall()
        finally:
            conn.close()
        return {
            "items": [_product_dto(row) for row in rows],
            "total": int(total),
            "page": page,
            "pageSize": page_size,
        }

    def get_public_product(self, actor: dict[str, str] | None, product_id: str) -> dict[str, Any]:
        conn = self.db.connect()
        try:
            row = self._product_row(conn, product_id)
        finally:
            conn.close()
        if row is None:
            raise not_found("商品不存在或已删除")
        is_owner = actor is not None and (actor["id"] == row["seller_id"] or actor["role"] == "admin")
        if not is_owner:
            if row["violation"]:
                raise not_found("商品不存在或已删除")
            if row["status"] not in (PRODUCT_ON_SALE, PRODUCT_RESERVED):
                raise not_found("商品不存在或已下架")
        return _product_dto(row)

    def list_seller_products(self, actor: dict[str, str]) -> dict[str, Any]:
        self.require_seller(actor)
        conn = self.db.connect()
        try:
            rows = conn.execute(
                "SELECT p.*, a.display_name AS seller_name FROM products p "
                "LEFT JOIN accounts a ON a.id = p.seller_id "
                "WHERE p.seller_id = ? AND p.source = 'web' ORDER BY p.seq DESC",
                (actor["id"],),
            ).fetchall()
        finally:
            conn.close()
        return {"items": [_product_dto(row) for row in rows]}

    def create_seller_product(self, actor: dict[str, str], fields: dict[str, Any]) -> dict[str, Any]:
        self.require_seller(actor)
        status = PRODUCT_PENDING if fields["action"] == "submit" else PRODUCT_DRAFT

        def operation(conn: sqlite3.Connection) -> dict[str, Any]:
            now = _now()
            cursor = conn.execute(
                "INSERT INTO products (value, title, category, description, seller_id, status, created_at, "
                "condition, campus, updated_at, source) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'web')",
                (
                    fields["value"],
                    fields["title"],
                    fields["category"],
                    fields["description"],
                    actor["id"],
                    status,
                    now,
                    fields["condition"],
                    fields["campus"],
                    now,
                ),
            )
            seq = cursor.lastrowid
            product_id = f"I{seq}"
            conn.execute("UPDATE products SET id = ? WHERE seq = ?", (product_id, seq))
            self._log(conn, actor, "发布商品草稿" if status == PRODUCT_DRAFT else "提交商品审核",
                      "商品", product_id, fields["title"])
            row = self._product_row(conn, product_id)
            return _product_dto(row)

        return self.db.with_write_transaction(operation)

    def update_seller_product(self, actor: dict[str, str], product_id: str, changes: dict[str, Any]) -> dict[str, Any]:
        self.require_seller(actor)

        def operation(conn: sqlite3.Connection) -> dict[str, Any]:
            row = conn.execute(
                "SELECT * FROM products WHERE id = ? AND source = 'web'", (product_id,)
            ).fetchone()
            if row is None:
                raise not_found("商品不存在或已删除")
            if row["seller_id"] != actor["id"]:
                raise forbidden("只能修改自己发布的商品")
            status = row["status"]
            if status in (PRODUCT_PENDING, PRODUCT_RESERVED, PRODUCT_SOLD, PRODUCT_VIOLATION):
                raise ApiError(409, "INVALID_STATE", f"商品当前状态为“{status}”，不能编辑")
            key_fields = {"title", "value", "category", "condition", "campus"}
            key_changed = any(key in changes and changes[key] != row[key] for key in key_fields)
            if status == PRODUCT_ON_SALE and key_changed:
                raise ApiError(409, "NEED_OFF_SHELF", "已发布商品修改标题、价格、分类、成色或校区前请先下架并重新提交审核")
            if not changes:
                raise invalid_request("至少需要提交一个修改字段")
            assignments = []
            params: list[Any] = []
            for key, value in changes.items():
                column = {"value": "value"}.get(key, key)
                assignments.append(f"{column} = ?")
                params.append(value)
            assignments.append("updated_at = ?")
            params.append(_now())
            params.append(product_id)
            conn.execute(f"UPDATE products SET {', '.join(assignments)} WHERE id = ?", params)
            self._log(conn, actor, "修改商品", "商品", product_id, f"字段: {', '.join(changes.keys())}")
            return _product_dto(self._product_row(conn, product_id))

        return self.db.with_write_transaction(operation)

    def submit_seller_product(self, actor: dict[str, str], product_id: str) -> dict[str, Any]:
        self.require_seller(actor)

        def operation(conn: sqlite3.Connection) -> dict[str, Any]:
            row = conn.execute(
                "SELECT * FROM products WHERE id = ? AND source = 'web'", (product_id,)
            ).fetchone()
            if row is None:
                raise not_found("商品不存在或已删除")
            if row["seller_id"] != actor["id"]:
                raise forbidden("只能操作自己发布的商品")
            if row["status"] not in (PRODUCT_DRAFT, PRODUCT_REJECTED, PRODUCT_OFF_SHELF):
                raise ApiError(409, "INVALID_STATE", f"商品当前状态为“{row['status']}”，不能提交审核")
            now = _now()
            conn.execute(
                "UPDATE products SET status = ?, reject_reason = '', updated_at = ? WHERE id = ?",
                (PRODUCT_PENDING, now, product_id),
            )
            self._log(conn, actor, "提交商品审核", "商品", product_id, row["title"])
            return _product_dto(self._product_row(conn, product_id))

        return self.db.with_write_transaction(operation)

    def withdraw_seller_product(self, actor: dict[str, str], product_id: str) -> dict[str, Any]:
        self.require_seller(actor)

        def operation(conn: sqlite3.Connection) -> dict[str, Any]:
            row = conn.execute(
                "SELECT * FROM products WHERE id = ? AND source = 'web'", (product_id,)
            ).fetchone()
            if row is None:
                raise not_found("商品不存在或已删除")
            if row["seller_id"] != actor["id"]:
                raise forbidden("只能操作自己发布的商品")
            if row["status"] != PRODUCT_ON_SALE:
                raise ApiError(409, "INVALID_STATE", f"商品当前状态为“{row['status']}”，不能下架")
            conn.execute(
                "UPDATE products SET status = ?, updated_at = ? WHERE id = ?",
                (PRODUCT_OFF_SHELF, _now(), product_id),
            )
            self._log(conn, actor, "下架商品", "商品", product_id, row["title"])
            return _product_dto(self._product_row(conn, product_id))

        return self.db.with_write_transaction(operation)

    def delete_seller_product(self, actor: dict[str, str], product_id: str) -> None:
        self.require_seller(actor)

        def operation(conn: sqlite3.Connection) -> None:
            row = conn.execute(
                "SELECT * FROM products WHERE id = ? AND source = 'web'", (product_id,)
            ).fetchone()
            if row is None:
                raise not_found("商品不存在或已删除")
            if row["seller_id"] != actor["id"]:
                raise forbidden("只能操作自己发布的商品")
            if row["status"] not in (PRODUCT_DRAFT, PRODUCT_REJECTED):
                raise ApiError(409, "INVALID_STATE", "只有草稿或审核未通过的商品可以删除")
            conn.execute("DELETE FROM products WHERE id = ?", (product_id,))
            self._log(conn, actor, "删除商品", "商品", product_id, row["title"])

        self.db.with_write_transaction(operation)

    def list_admin_products(self, actor: dict[str, str], status: str | None = None) -> dict[str, Any]:
        self.require_admin(actor)
        sql = (
            "SELECT p.*, a.display_name AS seller_name FROM products p "
            "LEFT JOIN accounts a ON a.id = p.seller_id WHERE p.source = 'web'"
        )
        params: list[Any] = []
        if status:
            sql += " AND p.status = ?"
            params.append(status)
        sql += " ORDER BY p.seq DESC"
        conn = self.db.connect()
        try:
            rows = conn.execute(sql, params).fetchall()
        finally:
            conn.close()
        return {"items": [_product_dto(row) for row in rows]}

    def review_product(self, actor: dict[str, str], product_id: str, decision: str, reason: str) -> dict[str, Any]:
        self.require_admin(actor)

        def operation(conn: sqlite3.Connection) -> dict[str, Any]:
            row = conn.execute(
                "SELECT * FROM products WHERE id = ? AND source = 'web'", (product_id,)
            ).fetchone()
            if row is None:
                raise not_found("商品不存在或已删除")
            if row["status"] != PRODUCT_PENDING:
                raise ApiError(409, "INVALID_STATE", f"商品当前状态为“{row['status']}”，不在待审核状态")
            now = _now()
            if decision == "approve":
                conn.execute(
                    "UPDATE products SET status = ?, reject_reason = '', updated_at = ? WHERE id = ?",
                    (PRODUCT_ON_SALE, now, product_id),
                )
                self._notify(
                    conn, row["seller_id"], "审核结果", "商品审核通过",
                    f"您的商品《{row['title']}》已通过审核并上架。",
                    link=f"product/{product_id}", event_key=f"review-approve-{product_id}-{seq_key(now)}",
                )
                self._log(conn, actor, "审核通过", "商品", product_id, row["title"])
            else:
                conn.execute(
                    "UPDATE products SET status = ?, reject_reason = ?, updated_at = ? WHERE id = ?",
                    (PRODUCT_REJECTED, reason, now, product_id),
                )
                self._notify(
                    conn, row["seller_id"], "审核结果", "商品审核未通过",
                    f"您的商品《{row['title']}》未通过审核，原因：{reason}",
                    link=f"product/{product_id}", event_key=f"review-reject-{product_id}-{seq_key(now)}",
                )
                self._log(conn, actor, "审核驳回", "商品", product_id, f"{row['title']}：{reason}")
            return _product_dto(self._product_row(conn, product_id))

        return self.db.with_write_transaction(operation)

    # ------------------------------------------------------------------ 预约
    def create_reservation(self, actor: dict[str, str], product_id: str, note: str) -> dict[str, Any]:
        self.require_buyer(actor)

        def operation(conn: sqlite3.Connection) -> dict[str, Any]:
            product = conn.execute(
                "SELECT * FROM products WHERE id = ? AND source = 'web'", (product_id,)
            ).fetchone()
            if product is None:
                raise not_found("商品不存在或已删除")
            if product["status"] != PRODUCT_ON_SALE:
                raise ApiError(409, "INVALID_STATE", "商品当前不可预约（可能已被预约、下架或售出）")
            if product["seller_id"] == actor["id"]:
                raise forbidden("不能预约自己发布的商品")
            active = conn.execute(
                "SELECT 1 FROM reservations WHERE product_id = ? AND status IN (?, ?)",
                (product_id, RES_PENDING, RES_CONFIRMED),
            ).fetchone()
            if active:
                raise ApiError(409, "ALREADY_RESERVED", "该商品已有有效预约")
            now = _now()
            cursor = conn.execute(
                "INSERT INTO reservations (product_id, buyer_id, seller_id, status, note, created_at, updated_at) "
                "VALUES (?, ?, ?, ?, ?, ?, ?)",
                (product_id, actor["id"], product["seller_id"], RES_PENDING, note, now, now),
            )
            seq = cursor.lastrowid
            reservation_id = f"R{seq}"
            conn.execute("UPDATE reservations SET id = ? WHERE seq = ?", (reservation_id, seq))
            conn.execute(
                "UPDATE products SET status = ?, updated_at = ? WHERE id = ?", (PRODUCT_RESERVED, now, product_id)
            )
            self._notify(
                conn, product["seller_id"], "预约", "收到新的预约",
                f"{actor['displayName']} 预约了您的商品《{product['title']}》，请及时确认。",
                link=f"reservation/{reservation_id}", event_key=f"reserve-create-{reservation_id}",
            )
            self._log(conn, actor, "发起预约", "预约", reservation_id, f"商品 {product_id}《{product['title']}》")
            return self._reservation_dto(self._reservation_row(conn, reservation_id))

        return self.db.with_write_transaction(operation)

    def list_reservations(self, actor: dict[str, str]) -> dict[str, Any]:
        conn = self.db.connect()
        try:
            base = (
                "SELECT r.*, p.title AS product_title, p.value AS product_value, p.status AS product_status, "
                "b.display_name AS buyer_name, s.display_name AS seller_name "
                "FROM reservations r JOIN products p ON p.id = r.product_id "
                "JOIN accounts b ON b.id = r.buyer_id JOIN accounts s ON s.id = r.seller_id "
            )
            if actor["role"] == "admin":
                rows = conn.execute(base + "ORDER BY r.seq DESC").fetchall()
            elif actor["role"] == "seller":
                rows = conn.execute(base + "WHERE r.seller_id = ? ORDER BY r.seq DESC", (actor["id"],)).fetchall()
            else:
                rows = conn.execute(base + "WHERE r.buyer_id = ? ORDER BY r.seq DESC", (actor["id"],)).fetchall()
        finally:
            conn.close()
        return {"items": [self._reservation_dto(row) for row in rows]}

    def confirm_reservation(self, actor: dict[str, str], reservation_id: str) -> dict[str, Any]:
        self.require_seller(actor)

        def operation(conn: sqlite3.Connection) -> dict[str, Any]:
            row = conn.execute("SELECT * FROM reservations WHERE id = ?", (reservation_id,)).fetchone()
            if row is None:
                raise not_found("预约不存在")
            if row["seller_id"] != actor["id"]:
                raise forbidden("只能处理自己商品的预约")
            if row["status"] != RES_PENDING:
                raise ApiError(409, "INVALID_STATE", f"预约当前状态为“{row['status']}”，不能确认")
            now = _now()
            conn.execute(
                "UPDATE reservations SET status = ?, updated_at = ? WHERE id = ?",
                (RES_CONFIRMED, now, reservation_id),
            )
            product = conn.execute("SELECT title FROM products WHERE id = ?", (row["product_id"],)).fetchone()
            self._notify(
                conn, row["buyer_id"], "预约", "预约已确认",
                f"卖家已确认您对《{product['title']}》的预约，请按约定完成线下交易。",
                link=f"reservation/{reservation_id}", event_key=f"reserve-confirm-{reservation_id}",
            )
            self._log(conn, actor, "确认预约", "预约", reservation_id, product["title"])
            return self._reservation_dto(self._reservation_row(conn, reservation_id))

        return self.db.with_write_transaction(operation)

    def reject_reservation(self, actor: dict[str, str], reservation_id: str, reason: str = "") -> dict[str, Any]:
        self.require_seller(actor)

        def operation(conn: sqlite3.Connection) -> dict[str, Any]:
            row = conn.execute("SELECT * FROM reservations WHERE id = ?", (reservation_id,)).fetchone()
            if row is None:
                raise not_found("预约不存在")
            if row["seller_id"] != actor["id"]:
                raise forbidden("只能处理自己商品的预约")
            if row["status"] != RES_PENDING:
                raise ApiError(409, "INVALID_STATE", f"预约当前状态为“{row['status']}”，不能拒绝")
            now = _now()
            cancel_reason = f"卖家拒绝：{reason}" if reason else "卖家拒绝"
            conn.execute(
                "UPDATE reservations SET status = ?, cancel_reason = ?, updated_at = ? WHERE id = ?",
                (RES_CANCELLED, cancel_reason, now, reservation_id),
            )
            conn.execute(
                "UPDATE products SET status = ?, updated_at = ? WHERE id = ? AND status = ?",
                (PRODUCT_ON_SALE, now, row["product_id"], PRODUCT_RESERVED),
            )
            product = conn.execute("SELECT title FROM products WHERE id = ?", (row["product_id"],)).fetchone()
            self._notify(
                conn, row["buyer_id"], "预约", "预约被拒绝",
                f"卖家拒绝了您对《{product['title']}》的预约。{cancel_reason}",
                link=f"reservation/{reservation_id}", event_key=f"reserve-reject-{reservation_id}",
            )
            self._log(conn, actor, "拒绝预约", "预约", reservation_id, f"{product['title']}：{cancel_reason}")
            return self._reservation_dto(self._reservation_row(conn, reservation_id))

        return self.db.with_write_transaction(operation)

    def cancel_reservation(self, actor: dict[str, str], reservation_id: str, reason: str = "") -> dict[str, Any]:
        def operation(conn: sqlite3.Connection) -> dict[str, Any]:
            row = conn.execute("SELECT * FROM reservations WHERE id = ?", (reservation_id,)).fetchone()
            if row is None:
                raise not_found("预约不存在")
            if actor["role"] == "buyer" and row["buyer_id"] == actor["id"]:
                pass
            elif actor["role"] == "seller" and row["seller_id"] == actor["id"]:
                if row["status"] == RES_CONFIRMED and not reason:
                    raise invalid_request("卖家取消已确认预约需要填写理由")
            else:
                raise forbidden("无权取消该预约")
            if row["status"] not in ACTIVE_RESERVATION_STATUSES:
                raise ApiError(409, "INVALID_STATE", f"预约当前状态为“{row['status']}”，不能取消")
            now = _now()
            if actor["role"] == "buyer":
                cancel_reason = f"买家取消：{reason}" if reason else "买家取消"
                notify_user = row["seller_id"]
                notify_title = "买家取消预约"
                notify_body = f"买家取消了商品《{self._product_title(conn, row['product_id'])}》的预约。"
            else:
                cancel_reason = reason or "卖家取消"
                notify_user = row["buyer_id"]
                notify_title = "卖家取消预约"
                notify_body = f"卖家取消了您对《{self._product_title(conn, row['product_id'])}》的预约：{cancel_reason}"
            conn.execute(
                "UPDATE reservations SET status = ?, cancel_reason = ?, updated_at = ? WHERE id = ?",
                (RES_CANCELLED, cancel_reason, now, reservation_id),
            )
            conn.execute(
                "UPDATE products SET status = ?, updated_at = ? WHERE id = ? AND status = ?",
                (PRODUCT_ON_SALE, now, row["product_id"], PRODUCT_RESERVED),
            )
            self._notify(
                conn, notify_user, "预约", notify_title, notify_body,
                link=f"reservation/{reservation_id}", event_key=f"reserve-cancel-{reservation_id}",
            )
            self._log(conn, actor, "取消预约", "预约", reservation_id, cancel_reason)
            return self._reservation_dto(self._reservation_row(conn, reservation_id))

        return self.db.with_write_transaction(operation)

    def complete_reservation(self, actor: dict[str, str], reservation_id: str) -> dict[str, Any]:
        self.require_buyer(actor)

        def operation(conn: sqlite3.Connection) -> dict[str, Any]:
            row = conn.execute("SELECT * FROM reservations WHERE id = ?", (reservation_id,)).fetchone()
            if row is None:
                raise not_found("预约不存在")
            if row["buyer_id"] != actor["id"]:
                raise forbidden("只能确认自己的预约")
            if row["status"] != RES_CONFIRMED:
                raise ApiError(409, "INVALID_STATE", f"预约当前状态为“{row['status']}”，只有已确认预约可以确认完成")
            now = _now()
            conn.execute(
                "UPDATE reservations SET status = ?, updated_at = ? WHERE id = ?",
                (RES_COMPLETED, now, reservation_id),
            )
            conn.execute(
                "UPDATE products SET status = ?, sold_at = ?, updated_at = ? WHERE id = ?",
                (PRODUCT_SOLD, now, now, row["product_id"]),
            )
            product = conn.execute("SELECT title FROM products WHERE id = ?", (row["product_id"],)).fetchone()
            self._notify(
                conn, row["seller_id"], "交易", "交易已完成",
                f"买家已确认完成《{product['title']}》的交易。",
                link=f"product/{row['product_id']}", event_key=f"reserve-complete-{reservation_id}",
            )
            self._log(conn, actor, "确认交易完成", "预约", reservation_id, product["title"])
            return self._reservation_dto(self._reservation_row(conn, reservation_id))

        return self.db.with_write_transaction(operation)

    @staticmethod
    def _product_title(conn: sqlite3.Connection, product_id: str) -> str:
        row = conn.execute("SELECT title FROM products WHERE id = ?", (product_id,)).fetchone()
        return row["title"] if row else product_id

    # ------------------------------------------------------------------ 举报
    def create_report(self, actor: dict[str, str], product_id: str, reason: str, detail: str) -> dict[str, Any]:
        if actor["role"] == "admin":
            raise forbidden("管理员不通过举报接口举报商品")

        def operation(conn: sqlite3.Connection) -> dict[str, Any]:
            product = conn.execute("SELECT * FROM products WHERE id = ? AND source = 'web'", (product_id,)).fetchone()
            if product is None or product["violation"]:
                raise not_found("商品不存在或已删除")
            if product["seller_id"] == actor["id"]:
                raise forbidden("不能举报自己发布的商品")
            if product["status"] not in (PRODUCT_ON_SALE, PRODUCT_RESERVED, PRODUCT_SOLD):
                raise not_found("商品不存在或已下架")
            existing = conn.execute(
                "SELECT id FROM reports WHERE product_id = ? AND reporter_id = ? AND status = ?",
                (product_id, actor["id"], REPORT_PENDING),
            ).fetchone()
            if existing:
                raise ApiError(409, "ALREADY_REPORTED", "您已举报过该商品，请等待管理员处理")
            now = _now()
            cursor = conn.execute(
                "INSERT INTO reports (product_id, reporter_id, reason, detail, status, created_at) "
                "VALUES (?, ?, ?, ?, ?, ?)",
                (product_id, actor["id"], reason, detail, REPORT_PENDING, now),
            )
            seq = cursor.lastrowid
            report_id = f"P{seq}"
            conn.execute("UPDATE reports SET id = ? WHERE seq = ?", (report_id, seq))
            self._log(conn, actor, "提交举报", "举报", report_id, f"商品 {product_id}：{reason}")
            return self._report_dto(self._report_row(conn, report_id))

        return self.db.with_write_transaction(operation)

    def list_reports(self, actor: dict[str, str], status: str | None = None) -> dict[str, Any]:
        self.require_admin(actor)
        sql = (
            "SELECT rp.*, p.title AS product_title, p.status AS product_status, "
            "a.display_name AS reporter_name, h.display_name AS handler_name "
            "FROM reports rp JOIN products p ON p.id = rp.product_id "
            "JOIN accounts a ON a.id = rp.reporter_id "
            "LEFT JOIN accounts h ON h.id = rp.handler_id"
        )
        params: list[Any] = []
        if status:
            sql += " WHERE rp.status = ?"
            params.append(status)
        sql += " ORDER BY rp.seq DESC"
        conn = self.db.connect()
        try:
            rows = conn.execute(sql, params).fetchall()
        finally:
            conn.close()
        return {"items": [self._report_dto(row) for row in rows]}

    def handle_report(self, actor: dict[str, str], report_id: str, action: str, note: str) -> dict[str, Any]:
        self.require_admin(actor)

        def operation(conn: sqlite3.Connection) -> dict[str, Any]:
            report = conn.execute("SELECT * FROM reports WHERE id = ?", (report_id,)).fetchone()
            if report is None:
                raise not_found("举报记录不存在")
            if report["status"] != REPORT_PENDING:
                raise ApiError(409, "INVALID_STATE", f"举报当前状态为“{report['status']}”，已处理")
            now = _now()
            product = conn.execute("SELECT * FROM products WHERE id = ?", (report["product_id"],)).fetchone()
            if action == "dismiss":
                conn.execute(
                    "UPDATE reports SET status = ?, handler_id = ?, handle_note = ?, handled_at = ? WHERE id = ?",
                    (REPORT_DISMISSED, actor["id"], note, now, report_id),
                )
                if product:
                    self._notify(
                        conn, report["reporter_id"], "举报", "举报处理结果",
                        f"您对《{product['title']}》的举报经核查未发现违规，已驳回。",
                        event_key=f"report-dismiss-{report_id}",
                    )
                self._log(conn, actor, "驳回举报", "举报", report_id, note or "未发现违规")
            else:
                conn.execute(
                    "UPDATE reports SET status = ?, handler_id = ?, handle_note = ?, handled_at = ? WHERE id = ?",
                    (REPORT_VIOLATION, actor["id"], note, now, report_id),
                )
                if product:
                    if product["status"] == PRODUCT_SOLD:
                        # 已售出商品只增加违规标记并隐藏，不回退状态、不取消已完成预约。
                        conn.execute(
                            "UPDATE products SET violation = 1, updated_at = ? WHERE id = ?", (now, product["id"])
                        )
                    else:
                        active = conn.execute(
                            "SELECT id, buyer_id FROM reservations WHERE product_id = ? AND status IN (?, ?)",
                            (product["id"], RES_PENDING, RES_CONFIRMED),
                        ).fetchall()
                        for res in active:
                            conn.execute(
                                "UPDATE reservations SET status = ?, cancel_reason = ?, updated_at = ? WHERE id = ?",
                                (RES_CANCELLED, "商品违规下架", now, res["id"]),
                            )
                            self._notify(
                                conn, res["buyer_id"], "预约取消", "预约已取消",
                                f"商品《{product['title']}》因违规被下架，相关预约已取消。",
                                event_key=f"report-cancel-{res['id']}",
                            )
                        conn.execute(
                            "UPDATE products SET status = ?, violation = 1, updated_at = ? WHERE id = ?",
                            (PRODUCT_VIOLATION, now, product["id"]),
                        )
                    self._notify(
                        conn, product["seller_id"], "违规处理", "商品违规处理通知",
                        f"您的商品《{product['title']}》被确认违规并已下架/隐藏。{note}",
                        event_key=f"report-violation-seller-{report_id}",
                    )
                    self._notify(
                        conn, report["reporter_id"], "举报", "举报处理结果",
                        f"您对《{product['title']}》的举报已核实，商品已作违规处理。",
                        event_key=f"report-violation-reporter-{report_id}",
                    )
                    self._log(conn, actor, "确认违规并处理商品", "举报", report_id,
                              f"商品 {product['id']}：{note or '确认违规'}")
                else:
                    self._log(conn, actor, "确认违规（商品已不存在）", "举报", report_id, note)
            return self._report_dto(self._report_row(conn, report_id))

        return self.db.with_write_transaction(operation)

    # ------------------------------------------------------------------ 通知
    def list_notifications(self, actor: dict[str, str]) -> dict[str, Any]:
        conn = self.db.connect()
        try:
            rows = conn.execute(
                "SELECT * FROM notifications WHERE user_id = ? ORDER BY seq DESC LIMIT 100",
                (actor["id"],),
            ).fetchall()
            unread = conn.execute(
                "SELECT COUNT(*) AS c FROM notifications WHERE user_id = ? AND is_read = 0",
                (actor["id"],),
            ).fetchone()["c"]
        finally:
            conn.close()
        return {"items": [self._notification_dto(row) for row in rows], "unread": int(unread)}

    def mark_notification_read(self, actor: dict[str, str], notification_id: str) -> dict[str, Any]:
        def operation(conn: sqlite3.Connection) -> dict[str, Any]:
            row = conn.execute("SELECT * FROM notifications WHERE id = ?", (notification_id,)).fetchone()
            if row is None or row["user_id"] != actor["id"]:
                raise not_found("通知不存在")
            conn.execute("UPDATE notifications SET is_read = 1 WHERE id = ?", (notification_id,))
            return {"ok": True}

        return self.db.with_write_transaction(operation)

    def mark_all_notifications_read(self, actor: dict[str, str]) -> dict[str, Any]:
        def operation(conn: sqlite3.Connection) -> dict[str, Any]:
            conn.execute("UPDATE notifications SET is_read = 1 WHERE user_id = ? AND is_read = 0", (actor["id"],))
            return {"ok": True}

        return self.db.with_write_transaction(operation)

    # ------------------------------------------------------------------ 统计与日志
    def seller_stats(self, actor: dict[str, str]) -> dict[str, Any]:
        self.require_seller(actor)
        conn = self.db.connect()
        try:
            product_rows = conn.execute(
                "SELECT status, COUNT(*) AS c FROM products WHERE seller_id = ? AND source = 'web' GROUP BY status",
                (actor["id"],),
            ).fetchall()
            products_by_status = {row["status"]: int(row["c"]) for row in product_rows}
            total_products = sum(products_by_status.values())
            res_rows = conn.execute(
                "SELECT status, COUNT(*) AS c FROM reservations WHERE seller_id = ? GROUP BY status",
                (actor["id"],),
            ).fetchall()
            reservations_by_status = {row["status"]: int(row["c"]) for row in res_rows}
            total_reservations = sum(reservations_by_status.values())
            revenue_row = conn.execute(
                "SELECT COALESCE(SUM(p.value), 0) AS s FROM reservations r JOIN products p ON p.id = r.product_id "
                "WHERE r.seller_id = ? AND r.status = ?",
                (actor["id"], RES_COMPLETED),
            ).fetchone()
            completed = reservations_by_status.get(RES_COMPLETED, 0)
            active = reservations_by_status.get(RES_PENDING, 0) + reservations_by_status.get(RES_CONFIRMED, 0)
        finally:
            conn.close()
        return {
            "productsByStatus": products_by_status,
            "totalProducts": total_products,
            "reservationsByStatus": reservations_by_status,
            "totalReservations": total_reservations,
            "activeReservations": active,
            "completedReservations": completed,
            "completedSalesCents": int(revenue_row["s"]),
        }

    def admin_stats(self, actor: dict[str, str]) -> dict[str, Any]:
        self.require_admin(actor)
        conn = self.db.connect()
        try:
            accounts = conn.execute(
                "SELECT role, status, COUNT(*) AS c FROM accounts GROUP BY role, status"
            ).fetchall()
            products = conn.execute(
                "SELECT status, COUNT(*) AS c FROM products WHERE source = 'web' GROUP BY status"
            ).fetchall()
            reports_pending = conn.execute(
                "SELECT COUNT(*) AS c FROM reports WHERE status = ?", (REPORT_PENDING,)
            ).fetchone()["c"]
            reservations_active = conn.execute(
                "SELECT COUNT(*) AS c FROM reservations WHERE status IN (?, ?)", (RES_PENDING, RES_CONFIRMED)
            ).fetchone()["c"]
            total_accounts = conn.execute("SELECT COUNT(*) AS c FROM accounts").fetchone()["c"]
            total_products = conn.execute("SELECT COUNT(*) AS c FROM products WHERE source = 'web'").fetchone()["c"]
        finally:
            conn.close()
        return {
            "totalAccounts": int(total_accounts),
            "totalProducts": int(total_products),
            "productsByStatus": {row["status"]: int(row["c"]) for row in products},
            "accountsByRole": {row["role"]: sum(int(x["c"]) for x in accounts if x["role"] == row["role"])
                               for row in accounts},
            "accountsByStatus": {row["status"]: sum(int(x["c"]) for x in accounts if x["status"] == row["status"])
                                 for row in accounts},
            "pendingReports": int(reports_pending),
            "activeReservations": int(reservations_active),
        }

    def list_logs(self, actor: dict[str, str], filters: dict[str, Any]) -> dict[str, Any]:
        self.require_admin(actor)
        where = []
        params: list[Any] = []
        if filters.get("keyword"):
            keyword = "%" + filters["keyword"].replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
            where.append("(actor_name LIKE ? ESCAPE '\\' OR action LIKE ? ESCAPE '\\' OR target_id LIKE ? ESCAPE '\\' OR detail LIKE ? ESCAPE '\\')")
            params.extend([keyword, keyword, keyword, keyword])
        if filters.get("action"):
            where.append("action = ?")
            params.append(filters["action"])
        where_sql = (" WHERE " + " AND ".join(where)) if where else ""
        page = filters.get("page", 1)
        page_size = filters.get("pageSize", 20)
        offset = (page - 1) * page_size
        conn = self.db.connect()
        try:
            total = conn.execute(f"SELECT COUNT(*) AS c FROM operation_logs{where_sql}", params).fetchone()["c"]
            rows = conn.execute(
                f"SELECT * FROM operation_logs{where_sql} ORDER BY seq DESC LIMIT ? OFFSET ?",
                (*params, page_size, offset),
            ).fetchall()
        finally:
            conn.close()
        return {
            "items": [self._log_dto(row) for row in rows],
            "total": int(total),
            "page": page,
            "pageSize": page_size,
        }


def seq_key(timestamp: str) -> str:
    """把时间戳转换为可用于 event_key 的短字符串。"""
    return timestamp.replace(":", "").replace("-", "").replace("+", "")
