"""可选的命令行入口，与 HTTP 入口共用 MarketService 业务层。

示例：
  DATA_DIR=./data python -m app.cli register alice "Alice"
  DATA_DIR=./data python -m app.cli list-items

注册时密码通过终端隐藏输入，不进入命令行历史。
"""

from __future__ import annotations

import argparse
import getpass
import json
import os
import sys

from .db import Database
from .errors import ApiError
from .service import MarketService


def build_service() -> MarketService:
    return MarketService(Database(os.environ.get("DATA_DIR", "/data")), bootstrap_token=os.environ.get("COURSE_BOOTSTRAP_TOKEN"))


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(prog="python -m app.cli", description="拾光集市命令行入口（与 HTTP 共用业务层）")
    sub = parser.add_subparsers(dest="command", required=True)
    register = sub.add_parser("register", help="注册普通账号")
    register.add_argument("username")
    register.add_argument("display_name", nargs="?")
    sub.add_parser("list-items", help="列出全部商品记录")
    args = parser.parse_args(argv)
    service = build_service()
    try:
        if args.command == "register":
            password = getpass.getpass("密码（8-128 个字符）: ")
            confirm = getpass.getpass("再次输入密码: ")
            if password != confirm:
                print("两次密码不一致", file=sys.stderr)
                return 1
            account = service.register_account(args.username, password, args.display_name)
            print(json.dumps(account, ensure_ascii=False))
        elif args.command == "list-items":
            # CLI 演示直接查询存储层；HTTP 入口额外完成认证与授权。
            conn = service.db.connect()
            try:
                rows = conn.execute("SELECT id, value FROM products ORDER BY seq ASC").fetchall()
            finally:
                conn.close()
            print(json.dumps({"items": [{"id": r["id"], "value": r["value"]} for r in rows]}, ensure_ascii=False))
    except ApiError as error:
        print(json.dumps({"code": error.code, "message": error.message}, ensure_ascii=False), file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
