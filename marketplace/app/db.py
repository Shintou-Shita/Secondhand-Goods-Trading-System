"""SQLite 持久化与表结构（实验五 API + 最终整合版业务表）。"""

from __future__ import annotations

import os
import sqlite3
import time
from pathlib import Path

SCHEMA = """
CREATE TABLE IF NOT EXISTS meta (
    key   TEXT PRIMARY KEY,
    value TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS accounts (
    id            TEXT PRIMARY KEY,
    username      TEXT NOT NULL UNIQUE,
    display_name  TEXT NOT NULL,
    role          TEXT NOT NULL,
    status        TEXT NOT NULL,
    password_hash TEXT NOT NULL,
    is_initial    INTEGER NOT NULL DEFAULT 0,
    created_at    TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS sessions (
    token_hash TEXT PRIMARY KEY,
    account_id TEXT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
    created_at TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_sessions_account ON sessions(account_id);

CREATE TABLE IF NOT EXISTS products (
    seq           INTEGER PRIMARY KEY AUTOINCREMENT,
    id            TEXT UNIQUE,
    value         INTEGER NOT NULL,
    title         TEXT NOT NULL,
    category      TEXT NOT NULL DEFAULT '其他',
    description   TEXT NOT NULL DEFAULT '',
    seller_id     TEXT NOT NULL,
    status        TEXT NOT NULL DEFAULT '已发布',
    created_at    TEXT NOT NULL,
    condition     TEXT NOT NULL DEFAULT '轻微使用痕迹',
    campus        TEXT NOT NULL DEFAULT '鼓楼校区',
    reject_reason TEXT NOT NULL DEFAULT '',
    updated_at    TEXT NOT NULL DEFAULT '',
    sold_at       TEXT,
    source        TEXT NOT NULL DEFAULT 'api',
    violation     INTEGER NOT NULL DEFAULT 0,
    view_count    INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS reservations (
    seq        INTEGER PRIMARY KEY AUTOINCREMENT,
    id         TEXT UNIQUE,
    product_id TEXT NOT NULL,
    buyer_id   TEXT NOT NULL,
    seller_id  TEXT NOT NULL,
    status     TEXT NOT NULL DEFAULT '待确认',
    note       TEXT NOT NULL DEFAULT '',
    cancel_reason TEXT NOT NULL DEFAULT '',
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_reservation_active
    ON reservations(product_id)
    WHERE status IN ('待确认', '已确认');

CREATE TABLE IF NOT EXISTS reports (
    seq         INTEGER PRIMARY KEY AUTOINCREMENT,
    id          TEXT UNIQUE,
    product_id  TEXT NOT NULL,
    reporter_id TEXT NOT NULL,
    reason      TEXT NOT NULL,
    detail      TEXT NOT NULL DEFAULT '',
    status      TEXT NOT NULL DEFAULT '待处理',
    handler_id  TEXT,
    handle_note TEXT NOT NULL DEFAULT '',
    created_at  TEXT NOT NULL,
    handled_at  TEXT
);

CREATE TABLE IF NOT EXISTS notifications (
    seq        INTEGER PRIMARY KEY AUTOINCREMENT,
    id         TEXT UNIQUE,
    user_id    TEXT NOT NULL,
    type       TEXT NOT NULL DEFAULT '系统',
    title      TEXT NOT NULL,
    body       TEXT NOT NULL DEFAULT '',
    link       TEXT NOT NULL DEFAULT '',
    event_key  TEXT UNIQUE,
    is_read    INTEGER NOT NULL DEFAULT 0,
    created_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS operation_logs (
    seq         INTEGER PRIMARY KEY AUTOINCREMENT,
    id          TEXT UNIQUE,
    actor_id    TEXT,
    actor_name  TEXT NOT NULL,
    action      TEXT NOT NULL,
    target_type TEXT NOT NULL,
    target_id   TEXT NOT NULL,
    detail      TEXT NOT NULL DEFAULT '',
    created_at  TEXT NOT NULL
);
"""

PRODUCT_MIGRATIONS = {
    "condition": "TEXT NOT NULL DEFAULT '轻微使用痕迹'",
    "campus": "TEXT NOT NULL DEFAULT '鼓楼校区'",
    "reject_reason": "TEXT NOT NULL DEFAULT ''",
    "updated_at": "TEXT NOT NULL DEFAULT ''",
    "sold_at": "TEXT",
    "source": "TEXT NOT NULL DEFAULT 'api'",
    "violation": "INTEGER NOT NULL DEFAULT 0",
    "view_count": "INTEGER NOT NULL DEFAULT 0",
}


class Database:
    def __init__(self, data_dir: str | None = None):
        self.data_dir = Path(data_dir or os.environ.get("DATA_DIR", "/data"))
        self.data_dir.mkdir(parents=True, exist_ok=True)
        self.path = self.data_dir / "market.db"

    def connect(self) -> sqlite3.Connection:
        conn = sqlite3.connect(self.path, timeout=20.0, isolation_level=None)
        conn.row_factory = sqlite3.Row
        conn.execute("PRAGMA busy_timeout = 20000")
        conn.execute("PRAGMA foreign_keys = ON")
        return conn

    def initialize(self) -> None:
        conn = self.connect()
        try:
            conn.execute("PRAGMA journal_mode = WAL")
            conn.execute("PRAGMA synchronous = FULL")
            conn.executescript(SCHEMA)
            existing = {row["name"] for row in conn.execute("PRAGMA table_info(products)").fetchall()}
            for column, definition in PRODUCT_MIGRATIONS.items():
                if column not in existing:
                    conn.execute(f"ALTER TABLE products ADD COLUMN {column} {definition}")
            # 兼容实验五早期数据：将 on_sale 状态统一为中文业务状态。
            conn.execute("UPDATE products SET status = '已发布' WHERE status = 'on_sale'")
        finally:
            conn.close()

    def with_write_transaction(self, operation, retries: int = 5):
        """在 BEGIN IMMEDIATE 事务中执行写操作，遇到短暂锁冲突时重试。"""
        last_error: Exception | None = None
        for attempt in range(retries):
            conn = self.connect()
            try:
                conn.execute("BEGIN IMMEDIATE")
                try:
                    result = operation(conn)
                except BaseException:
                    conn.execute("ROLLBACK")
                    raise
                conn.execute("COMMIT")
                return result
            except sqlite3.OperationalError as exc:
                last_error = exc
                if "locked" not in str(exc).lower() and "busy" not in str(exc).lower():
                    raise
                time.sleep(0.03 * (attempt + 1))
            finally:
                conn.close()
        raise RuntimeError("数据库繁忙") from last_error
