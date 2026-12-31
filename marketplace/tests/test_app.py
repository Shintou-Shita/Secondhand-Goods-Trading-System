"""拾光集市整合版端到端测试（标准库 unittest，无第三方依赖）。

运行：python3 -m unittest discover -s tests -v
"""

from __future__ import annotations

import http.client
import json
import shutil
import tempfile
import threading
import unittest
import urllib.parse
from pathlib import Path

from app.db import Database
from app.http_api import JsonHTTPServer
from app.service import MarketService


class MarketplaceApiTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.tmp = tempfile.mkdtemp(prefix="market-test-", dir="/tmp")
        cls.token = "T" * 43
        cls.service = MarketService(Database(cls.tmp), bootstrap_token=cls.token)
        cls.server = JsonHTTPServer(("127.0.0.1", 0), cls.service)
        cls.port = cls.server.server_address[1]
        cls.thread = threading.Thread(target=cls.server.serve_forever, daemon=True)
        cls.thread.start()

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()
        cls.server.server_close()
        cls.thread.join(timeout=5)
        shutil.rmtree(cls.tmp, ignore_errors=True)

    def request(self, method, path, token=None, payload=None):
        headers = {}
        body = None
        if payload is not None:
            body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
            headers["Content-Type"] = "application/json"
        if token:
            headers["Authorization"] = "Bearer " + token
        conn = http.client.HTTPConnection("127.0.0.1", self.port, timeout=10)
        conn.request(method, path, body=body, headers=headers)
        response = conn.getresponse()
        raw = response.read()
        conn.close()
        data = None
        if raw:
            try:
                data = json.loads(raw.decode("utf-8"))
            except ValueError:
                data = raw.decode("utf-8", "replace")
        return response.status, data

    def login(self, username, password):
        status, data = self.request("POST", "/v1/auth/login", payload={"username": username, "password": password})
        self.assertEqual(200, status, data)
        return data["accessToken"], data["user"]

    def test_full_marketplace_flow(self):
        # 1. 空库就绪与初始化
        status, data = self.request("GET", "/v1/ready")
        self.assertEqual(200, status)
        self.assertEqual(False, data["initialized"])
        status, account = self.request(
            "POST", "/v1/bootstrap", token=self.token,
            payload={"username": "course_admin", "password": "Admin#2026"},
        )
        self.assertEqual(201, status, account)
        self.assertEqual("admin", account["role"])
        self.assertEqual("课程业务管理员", account["displayName"])
        admin_token, admin = self.login("course_admin", "Admin#2026")
        self.assertEqual(True, self.request("GET", "/v1/ready")[1]["initialized"])

        # 2. 注册买家并提升为卖家
        status, seller_acc = self.request(
            "POST", "/v1/accounts",
            payload={"username": "seller1", "password": "SellerPass1", "displayName": "卖家一号"},
        )
        self.assertEqual(201, status, seller_acc)
        self.assertEqual("buyer", seller_acc["role"])
        status, updated = self.request(
            "PUT", f"/v1/accounts/{seller_acc['id']}/access", token=admin_token,
            payload={"role": "seller", "status": "active"},
        )
        self.assertEqual(200, status, updated)
        self.assertEqual("seller", updated["role"])
        seller_token, _ = self.login("seller1", "SellerPass1")
        status, buyer_acc = self.request(
            "POST", "/v1/accounts", payload={"username": "buyer1", "password": "BuyerPass1"}
        )
        self.assertEqual(201, status, buyer_acc)
        buyer_token, _ = self.login("buyer1", "BuyerPass1")

        # 3. 卖家创建草稿、编辑并提交审核；管理员审核通过
        status, product = self.request(
            "POST", "/api/products", token=seller_token,
            payload={
                "title": "高数教材", "description": "九成新", "value": 2800,
                "category": "教材图书", "condition": "几乎全新", "campus": "鼓楼校区", "action": "draft",
            },
        )
        self.assertEqual(201, status, product)
        self.assertEqual("草稿", product["status"])
        product_id = product["id"]
        self.assertEqual(0, self.request("GET", "/api/products")[1]["total"])
        status, product = self.request(
            "PATCH", f"/api/products/{product_id}", token=seller_token,
            payload={"title": "高等数学 同济七版", "value": 3000},
        )
        self.assertEqual(200, status, product)
        status, product = self.request("POST", f"/api/products/{product_id}/submit", token=seller_token)
        self.assertEqual(200, status, product)
        self.assertEqual("待审核", product["status"])
        status, pending = self.request(
            "GET", "/api/admin/products?status=" + urllib.parse.quote("待审核"), token=admin_token
        )
        self.assertEqual(200, status)
        self.assertEqual([product_id], [p["id"] for p in pending["items"]])
        status, approved = self.request(
            "POST", f"/api/admin/products/{product_id}/review", token=admin_token,
            payload={"decision": "approve", "reason": ""},
        )
        self.assertEqual(200, status, approved)
        self.assertEqual("已发布", approved["status"])
        status, listing = self.request("GET", "/api/products?keyword=" + urllib.parse.quote("同济"))
        self.assertEqual(1, listing["total"])

        # 4. 已发布商品关键字段修改需先下架；描述可直接修改
        status, blocked = self.request(
            "PATCH", f"/api/products/{product_id}", token=seller_token, payload={"value": 3500}
        )
        self.assertEqual(409, status)
        self.assertEqual("NEED_OFF_SHELF", blocked["code"])
        status, edited = self.request(
            "PATCH", f"/api/products/{product_id}", token=seller_token, payload={"description": "笔记很少"}
        )
        self.assertEqual(200, status)
        self.assertEqual("笔记很少", edited["description"])

        # 5. 买家预约、卖家确认、买家确认完成
        status, reservation = self.request(
            "POST", f"/api/products/{product_id}/reservations", token=buyer_token, payload={"note": "周六下午取"}
        )
        self.assertEqual(201, status, reservation)
        self.assertEqual("待确认", reservation["status"])
        reservation_id = reservation["id"]
        status, _ = self.request(
            "POST", f"/api/products/{product_id}/reservations", token=buyer_token, payload={"note": "重复"}
        )
        self.assertEqual(409, status)
        status, confirmed = self.request(
            "POST", f"/api/reservations/{reservation_id}/confirm", token=seller_token
        )
        self.assertEqual(200, status)
        self.assertEqual("已确认", confirmed["status"])
        status, completed = self.request(
            "POST", f"/api/reservations/{reservation_id}/complete", token=buyer_token
        )
        self.assertEqual(200, status)
        self.assertEqual("已完成", completed["status"])
        self.assertEqual(404, self.request("GET", f"/api/products/{product_id}")[0])
        self.assertEqual(200, self.request("GET", f"/api/products/{product_id}", token=seller_token)[0])

        # 6. 第二个商品：取消预约恢复在售、下架、重新提交、驳回
        status, p2 = self.request(
            "POST", "/api/products", token=seller_token,
            payload={
                "title": "护眼台灯", "description": "宿舍用", "value": 2500,
                "category": "生活用品", "condition": "轻微使用痕迹", "campus": "仙林校区", "action": "submit",
            },
        )
        self.assertEqual(201, status)
        p2_id = p2["id"]
        self.request("POST", f"/api/admin/products/{p2_id}/review", token=admin_token,
                     payload={"decision": "approve", "reason": ""})
        status, r2 = self.request(
            "POST", f"/api/products/{p2_id}/reservations", token=buyer_token, payload={"note": ""}
        )
        self.assertEqual(201, status)
        status, cancelled = self.request(
            "POST", f"/api/reservations/{r2['id']}/cancel", token=buyer_token, payload={"reason": "不想要了"}
        )
        self.assertEqual(200, status)
        self.assertEqual("已取消", cancelled["status"])
        self.assertEqual("已发布", self.request("GET", f"/api/products/{p2_id}")[1]["status"])
        status, off = self.request("POST", f"/api/products/{p2_id}/withdraw", token=seller_token)
        self.assertEqual(200, status)
        self.assertEqual("已下架", off["status"])
        status, resubmitted = self.request("POST", f"/api/products/{p2_id}/submit", token=seller_token)
        self.assertEqual(200, status)
        self.assertEqual("待审核", resubmitted["status"])
        status, rejected = self.request(
            "POST", f"/api/admin/products/{p2_id}/review", token=admin_token,
            payload={"decision": "reject", "reason": "描述太简单"},
        )
        self.assertEqual(200, status)
        self.assertEqual("审核未通过", rejected["status"])
        self.assertEqual("描述太简单", rejected["rejectReason"])

        # 7. 举报与管理员处理、通知、统计、日志
        status, p3 = self.request(
            "POST", "/api/products", token=seller_token,
            payload={
                "title": "违规商品", "description": "测试", "value": 100,
                "category": "其他", "condition": "全新", "campus": "鼓楼校区", "action": "submit",
            },
        )
        p3_id = p3["id"]
        self.request("POST", f"/api/admin/products/{p3_id}/review", token=admin_token,
                     payload={"decision": "approve", "reason": ""})
        status, report = self.request(
            "POST", f"/api/products/{p3_id}/reports", token=buyer_token,
            payload={"reason": "违禁物品", "detail": "疑似违禁"},
        )
        self.assertEqual(201, status, report)
        self.assertEqual(409, self.request(
            "POST", f"/api/products/{p3_id}/reports", token=buyer_token,
            payload={"reason": "违禁物品", "detail": "重复"},
        )[0])
        status, handled = self.request(
            "POST", f"/api/reports/{report['id']}/handle", token=admin_token,
            payload={"action": "violation", "note": "确认违规"},
        )
        self.assertEqual(200, status, handled)
        self.assertEqual("已确认违规", handled["status"])
        self.assertEqual(404, self.request("GET", f"/api/products/{p3_id}", token=buyer_token)[0])
        status, notifications = self.request("GET", "/api/notifications", token=buyer_token)
        self.assertGreaterEqual(notifications["unread"], 1)
        self.request("POST", "/api/notifications/read-all", token=buyer_token)
        self.assertEqual(0, self.request("GET", "/api/notifications", token=buyer_token)[1]["unread"])
        status, stats = self.request("GET", "/api/seller/stats", token=seller_token)
        self.assertEqual(3, stats["totalProducts"])
        self.assertEqual(1, stats["completedReservations"])
        self.assertGreaterEqual(stats["completedSalesCents"], 3000)
        status, admin_stats = self.request("GET", "/api/admin/stats", token=admin_token)
        self.assertEqual(3, admin_stats["totalAccounts"])
        status, logs = self.request("GET", "/api/admin/logs", token=admin_token)
        self.assertGreaterEqual(logs["total"], 5)

        # 8. 权限：普通买家不能发布商品；停用卖家级联下架并撤销令牌
        self.assertEqual(403, self.request(
            "POST", "/api/products", token=buyer_token,
            payload={"title": "x", "value": 1, "category": "其他", "condition": "全新", "campus": "鼓楼校区"},
        )[0])
        status, p4 = self.request(
            "POST", "/api/products", token=seller_token,
            payload={
                "title": "待下架", "description": "测试", "value": 500,
                "category": "其他", "condition": "全新", "campus": "鼓楼校区", "action": "submit",
            },
        )
        p4_id = p4["id"]
        self.request("POST", f"/api/admin/products/{p4_id}/review", token=admin_token,
                     payload={"decision": "approve", "reason": ""})
        status, disabled = self.request(
            "PUT", f"/v1/accounts/{seller_acc['id']}/access", token=admin_token,
            payload={"role": "seller", "status": "disabled"},
        )
        self.assertEqual(200, status)
        self.assertEqual("disabled", disabled["status"])
        self.assertEqual("违规下架", self.request("GET", f"/api/products/{p4_id}", token=admin_token)[1]["status"])
        self.assertEqual(401, self.request("GET", "/api/seller/products", token=seller_token)[0])

        # 9. 静态前端
        conn = http.client.HTTPConnection("127.0.0.1", self.port, timeout=5)
        conn.request("GET", "/")
        response = conn.getresponse()
        body = response.read()
        conn.close()
        self.assertEqual(200, response.status)
        self.assertIn("拾光集市".encode("utf-8"), body)
        self.assertIn(b"/app.js", body)

    def test_lab5_contract_errors(self):
        # 关键实验五错误约定仍保持不变
        status, data = self.request("GET", "/v1/item")
        self.assertEqual(401, status)
        self.assertEqual("UNAUTHENTICATED", data["code"])
        status, data = self.request(
            "POST", "/v1/accounts", payload={"username": "x", "password": "12345678"}
        )
        self.assertEqual(422, status)
        self.assertEqual("INVALID_REQUEST", data["code"])


if __name__ == "__main__":
    unittest.main()
