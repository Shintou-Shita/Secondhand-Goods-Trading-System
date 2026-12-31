# 拾光集市 · 校园二手交易平台（软件工程课程项目）

本仓库记录了《软件工程》课程实验一至实验五的完整过程，并在 `final` 分支把需求、设计、实现、测试与容器化整合为一个真正可用的全栈软件。

## 最终整合软件

最终软件位于 [`marketplace/`](marketplace/README.md)：

- **后端**：Python 3.12 标准库（`http.server` + `sqlite3` + PBKDF2 密码哈希 + 随机 Bearer 令牌），无第三方依赖
- **前端**：原生 HTML / CSS / JavaScript 响应式单页应用（无外部 CDN，可离线使用）
- **功能**：买家 / 卖家 / 管理员三角色完整业务闭环 —— 商品发布、草稿、审核通过与驳回、下架与重新提交、搜索筛选、预约与取消、卖家确认、买家确认完成、举报与违规下架、消息通知、经营统计、只追加操作日志、账号角色与启停管理（停用卖家级联处理）
- **兼容**：保留实验五公共 API 契约（`/v1/*`），Docker 镜像默认监听 `0.0.0.0:8080`，数据持久化到 `/data`
- **快速启动**：

```bash
cd marketplace
export COURSE_BOOTSTRAP_TOKEN="$(python3 -c 'import secrets; print(secrets.token_urlsafe(32))')"
docker build --platform linux/amd64 --network=none --pull=false -t shiguang-market:latest .
docker volume create shiguang-data
docker run --rm --network=none --user 0:0 \
  --mount source=shiguang-data,target=/data \
  --entrypoint /bin/chmod shiguang-market:latest 1777 /data
docker run -d --name shiguang-market -p 127.0.0.1:8080:8080 \
  --mount source=shiguang-data,target=/data \
  -e COURSE_BOOTSTRAP_TOKEN shiguang-market:latest
# 浏览器打开 http://127.0.0.1:8080/ 按页面提示初始化管理员
```

演示数据写入：`docker exec -e DATA_DIR=/data shiguang-market python3 -m app.cli seed-demo`（演示账号见 `marketplace/README.md`）。

## 仓库结构与历史资料

| 路径 | 说明 |
| --- | --- |
| `marketplace/` | **最终整合版软件**（后端、前端、Dockerfile、测试、文档） |
| `project/` | 实验四桌面端 Java 项目（Swing + Gson + JUnit，保留供查阅与历史分析） |
| `code/` | 实验三 Java 实现快照（保留历史） |
| `containerization/` | 实验五 HTTP API / Docker 容器化实现（已被 `marketplace/` 整合升级取代） |
| `requirements.md`、`chat.txt` | 实验一需求与访谈记录 |
| `UML/`、`UI界面/`、`screenshots/` | 实验二/三 UML、界面原型与截图 |
| `analyze/`、`test/`、`.github/` | 实验四静态分析、测试、缺陷修复与 CI 工作流 |
| `历史分支 lab1`–`lab5` | 各次实验的独立记录（分支 `lab5` 含实验五代码与报告） |

## 说明

- 最终整合版沿用前序实验的“拾光集市（market）”领域模型、角色与商品/预约/举报/通知/日志业务规则，将实验五的 Python 服务扩展为完整 Web 应用。
- 仅使用 Python 标准库和原生前端，无需安装任何第三方依赖；`marketplace/tests` 可用 `python3 -m unittest` 直接运行。
