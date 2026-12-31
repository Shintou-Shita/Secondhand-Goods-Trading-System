"""服务入口：python -m app.main，监听 0.0.0.0:8080，数据写入 /data。"""

from __future__ import annotations

import os
import signal
import sys

from .db import Database
from .http_api import JsonHTTPServer
from .service import MarketService


def main() -> int:
    host = os.environ.get("HOST", "0.0.0.0")
    try:
        port = int(os.environ.get("PORT", "8080"))
    except ValueError:
        print("PORT 环境变量必须是整数", file=sys.stderr)
        return 2
    data_dir = os.environ.get("DATA_DIR", "/data")
    bootstrap_token = os.environ.get("COURSE_BOOTSTRAP_TOKEN", "")
    if not bootstrap_token:
        print("警告：未配置 COURSE_BOOTSTRAP_TOKEN，/v1/bootstrap 将始终返回 401", file=sys.stderr)

    try:
        database = Database(data_dir)
        service = MarketService(database, bootstrap_token=bootstrap_token)
        server = JsonHTTPServer((host, port), service)
    except Exception as exc:
        print(f"启动失败：{exc}", file=sys.stderr)
        return 1

    def _stop(_signum, _frame):
        raise KeyboardInterrupt

    signal.signal(signal.SIGTERM, _stop)
    print(f"market API listening on http://{host}:{port}, data_dir={data_dir}", flush=True)
    print(f"web UI: http://127.0.0.1:{port}/", flush=True)
    try:
        server.serve_forever(poll_interval=0.2)
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
