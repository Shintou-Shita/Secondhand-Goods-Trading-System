"""命令行入口：注册账号、查看记录、写入可选演示数据。"""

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
    return MarketService(
        Database(os.environ.get("DATA_DIR", "/data")),
        bootstrap_token=os.environ.get("COURSE_BOOTSTRAP_TOKEN"),
    )


def _public_from_row(row) -> dict:
    return {
        "id": row["id"],
        "username": row["username"],
        "displayName": row["display_name"],
        "role": row["role"],
        "status": row["status"],
    }


def seed_demo(service: MarketService) -> None:
    """写入一套可直接体验的演示数据（幂等：已有 Web 商品则跳过商品创建）。"""
    conn = service.db.connect()
    try:
        initial = conn.execute("SELECT * FROM accounts WHERE is_initial = 1").fetchone()
        has_web = conn.execute("SELECT COUNT(*) AS c FROM products WHERE source = 'web'").fetchone()["c"]
    finally:
        conn.close()

    if initial is None:
        if not service.bootstrap_token:
            raise ApiError(409, "NOT_INITIALIZED", "服务尚未初始化且未配置 COURSE_BOOTSTRAP_TOKEN，无法创建演示管理员")
        service.bootstrap_admin("admin", "admin123")
        conn = service.db.connect()
        try:
            initial = conn.execute("SELECT * FROM accounts WHERE is_initial = 1").fetchone()
        finally:
            conn.close()
    admin = _public_from_row(initial)

    def ensure_account(username: str, password: str, display: str, role: str) -> dict:
        conn = service.db.connect()
        try:
            row = conn.execute("SELECT * FROM accounts WHERE username = ?", (username,)).fetchone()
        finally:
            conn.close()
        if row is None:
            account = service.register_account(username, password, display)
        else:
            account = _public_from_row(row)
        if account["role"] != role:
            account = service.update_account_access(admin, account["id"], role, "active")
        return account

    seller = ensure_account("linxiao", "seller123", "林小夏", "seller")
    buyer = ensure_account("xiaobei", "buyer123", "小北", "buyer")
    if has_web:
        print("已存在 Web 商品，跳过演示商品创建。")
        print("演示账号：seller linxiao / seller123，buyer xiaobei / buyer123")
        return

    products = [
        ("高等数学 同济第七版 上下册", "教材图书", "几乎全新", "鼓楼校区", 2800,
         "大一高数教材，笔记很少，重点章节有少量荧光笔标记，不影响阅读。"),
        ("罗技 M720 无线鼠标", "数码电子", "轻微使用痕迹", "仙林校区", 8900,
         "支持三设备切换，续航正常，带原装接收器，换新鼠标所以出。"),
        ("宿舍护眼小台灯 可调光", "生活用品", "轻微使用痕迹", "鼓楼校区", 2500,
         "三档色温，USB 供电，宿舍书桌用很合适。"),
        ("尤尼克斯羽毛球拍 双拍", "运动户外", "几乎全新", "仙林校区", 12000,
         "体育课买来用过两次，送三个球和拍套。"),
        ("通勤双肩包 15.6 寸", "服饰鞋包", "轻微使用痕迹", "苏州校区", 4500,
         "可以放笔记本电脑，防泼水面料，拉链顺滑。"),
    ]
    created_ids = []
    for title, category, condition, campus, value, desc in products:
        product = service.create_seller_product(seller, {
            "title": title, "description": desc, "value": value, "category": category,
            "condition": condition, "campus": campus, "action": "submit",
        })
        service.review_product(admin, product["id"], "approve", "")
        created_ids.append(product["id"])

    # 一个待审核商品留给管理员后台演示
    service.create_seller_product(seller, {
        "title": "Kindle Paperwhite 4 8G 电子书阅读器",
        "description": "屏幕无划痕，带保护套，电池续航正常，适合看电子书。",
        "value": 32000, "category": "数码电子", "condition": "轻微使用痕迹",
        "campus": "鼓楼校区", "action": "submit",
    })
    # 一个草稿留给卖家工作台演示
    service.create_seller_product(seller, {
        "title": "闲置吉他 41 寸（草稿）",
        "description": "还没想好定价，先存草稿。",
        "value": 15000, "category": "其他", "condition": "明显使用痕迹",
        "campus": "仙林校区", "action": "draft",
    })
    # 一个演示预约
    if created_ids:
        service.create_reservation(buyer, created_ids[0], "周六下午在鼓楼校区当面交易可以吗？")
    print("演示数据已写入。")
    print("管理员：admin / admin123（若为新建）")
    print("卖家：linxiao / seller123，买家：xiaobei / buyer123")


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(prog="python -m app.cli", description="拾光集市命令行入口（与 HTTP 共用业务层）")
    sub = parser.add_subparsers(dest="command", required=True)
    register = sub.add_parser("register", help="注册普通账号（买家）")
    register.add_argument("username")
    register.add_argument("display_name", nargs="?")
    sub.add_parser("list-items", help="列出实验五 API 创建的业务记录")
    sub.add_parser("seed-demo", help="写入一套可直接体验的演示账号与商品（需已初始化或配置初始化令牌）")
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
            conn = service.db.connect()
            try:
                rows = conn.execute(
                    "SELECT id, value FROM products WHERE source = 'api' ORDER BY seq ASC"
                ).fetchall()
            finally:
                conn.close()
            print(json.dumps({"items": [{"id": r["id"], "value": r["value"]} for r in rows]}, ensure_ascii=False))
        elif args.command == "seed-demo":
            seed_demo(service)
    except ApiError as error:
        print(json.dumps({"code": error.code, "message": error.message}, ensure_ascii=False), file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
