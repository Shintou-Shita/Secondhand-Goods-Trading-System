"""拾光集市应用服务层。

HTTP 入口（app.http_api）与命令行入口（app.cli）共用这里的业务方法，
业务方法只接收普通 Python 参数并返回公开字段字典，不感知 HTTP 细节。

业务对象说明（market 二手交易项目）：
- 账号 Account：id / username / displayName / role / status
  角色支持 admin（业务管理员）、buyer（注册默认角色）、seller（保留的可选卖家角色）。
- 业务记录 Product（对应公共 API 的 /v1/item）：一条商品记录包含
  id、price(value，单位分)、title、category、description、seller_id、status、created_at。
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

_PUBLIC_ACCOUNT_FIELDS = ("id", "username", "displayName", "role", "status")


def _now() -> str:
    return datetime.now(timezone.utc).isoformat(timespec="seconds")


def _public_account(row: sqlite3.Row | dict[str, Any]) -> dict[str, str]:
    return {
        "id": row["id"],
        "username": row["username"],
        "displayName": row["display_name"] if "display_name" in row.keys() else row["displayName"],
        "role": row["role"],
        "status": row["status"],
    }


def _new_account_id() -> str:
    return "u" + secrets.token_hex(8)


class MarketService:
    def __init__(self, database: Database, bootstrap_token: str | None = None):
        self.db = database
        self.bootstrap_token = bootstrap_token or ""
        self.db.initialize()

    # ------------------------------------------------------------------ 就绪与初始化
    def ready(self) -> bool:
        """确认数据库可用并返回 initialized 标记。"""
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
        """原子创建唯一的初始业务管理员并写入 initialized 持久化标记。"""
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

    # ------------------------------------------------------------------ 账号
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
        """校验 Bearer 登录令牌，返回当前启用账号的公开字段。"""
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
        # admin 与本题默认角色 buyer 均可查询；保留的可选角色 seller 也允许查询。
        if actor["role"] not in ("admin", DEFAULT_ROLE, "seller"):
            raise forbidden()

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
            # 任一实际变化都会撤销目标账号的全部已有令牌；重新启用不会恢复它们。
            conn.execute("DELETE FROM sessions WHERE account_id = ?", (target_id,))
            updated = conn.execute(
                "SELECT id, username, display_name, role, status FROM accounts WHERE id = ?",
                (target_id,),
            ).fetchone()
            return _public_account(updated)

        return self.db.with_write_transaction(operation)

    # ------------------------------------------------------------------ 业务记录（Product / /v1/item）
    def create_product(self, actor: dict[str, str], value: int) -> str:
        """新增商品记录。HTTP 只提供价格 value，其余商品字段由服务端补齐。"""
        self.require_admin(actor)

        def operation(conn: sqlite3.Connection) -> str:
            cursor = conn.execute(
                "INSERT INTO products (value, title, category, description, seller_id, status, created_at) "
                "VALUES (?, ?, ?, ?, ?, ?, ?)",
                (value, "默认商品", "其他", "由 HTTP API 创建的默认商品", actor["id"], "on_sale", _now()),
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
            rows = conn.execute("SELECT id, value FROM products ORDER BY seq ASC").fetchall()
        finally:
            conn.close()
        return {"items": [{"id": row["id"], "value": int(row["value"])} for row in rows]}

    def get_product(self, actor: dict[str, str], item_id: str) -> dict[str, Any]:
        self.require_reader(actor)
        conn = self.db.connect()
        try:
            row = conn.execute("SELECT id, value FROM products WHERE id = ?", (item_id,)).fetchone()
        finally:
            conn.close()
        if row is None:
            raise not_found("指定的业务记录不存在或已删除")
        return {"id": row["id"], "value": int(row["value"])}

    def update_product(self, actor: dict[str, str], item_id: str, value: int) -> dict[str, Any]:
        """只更新商品标价，保留商品 ID、卖家、名称、分类等原有业务关联。"""
        self.require_admin(actor)

        def operation(conn: sqlite3.Connection) -> dict[str, Any]:
            row = conn.execute("SELECT id FROM products WHERE id = ?", (item_id,)).fetchone()
            if row is None:
                raise not_found("指定的业务记录不存在或已删除")
            conn.execute("UPDATE products SET value = ? WHERE id = ?", (value, item_id))
            return {"id": item_id, "value": int(value)}

        return self.db.with_write_transaction(operation)

    def delete_product(self, actor: dict[str, str], item_id: str) -> None:
        self.require_admin(actor)

        def operation(conn: sqlite3.Connection) -> None:
            row = conn.execute("SELECT id FROM products WHERE id = ?", (item_id,)).fetchone()
            if row is None:
                raise not_found("指定的业务记录不存在或已删除")
            conn.execute("DELETE FROM products WHERE id = ?", (item_id,))

        self.db.with_write_transaction(operation)
