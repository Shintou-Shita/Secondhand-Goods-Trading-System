# 拾光集市 · HTTP API 服务（实验五）

本目录是实验五 `code/` 构建上下文。基于前序实验的“拾光集市（二手交易 market）”领域，
把账号与商品（业务记录）逻辑抽取为与界面无关的应用服务层，并通过 HTTP API 对外提供
8 个账号相关操作和 5 个业务记录操作；同时提供 Dockerfile 用于离线构建与运行。

## 技术栈

| 项目 | 选择 |
| --- | --- |
| 语言 | Python 3.12（仅标准库，无第三方依赖） |
| HTTP 服务 | `http.server.ThreadingHTTPServer` |
| 数据存储 | SQLite，数据库文件 `/data/market.db`（卷持久化） |
| 密码 | PBKDF2-HMAC-SHA256 + 16 字节随机盐，100000 次迭代 |
| 会话令牌 | `secrets.token_urlsafe(32)` 生成 43 字符随机令牌，库中仅保存 SHA-256 摘要 |
| 权限角色 | `admin`（业务管理员）、`buyer`（注册默认角色）、`seller`（可选保留角色） |
| 项目标识 | `market` |

## 目录结构

```
code/
├── Dockerfile
├── .dockerignore
├── requirements.txt        # 说明无第三方依赖
├── wheels/README.md        # 离线依赖为零的说明
└── app/
    ├── main.py             # 入口：python -m app.main，监听 0.0.0.0:8080
    ├── http_api.py         # HTTP 路由、请求校验顺序、JSON 响应
    ├── service.py          # 应用服务层：MarketService（HTTP 与 CLI 共用）
    ├── validation.py       # JSON 解析、字段校验、金额整数语义（Decimal）
    ├── security.py         # 密码哈希、令牌生成/摘要、常量时间比较
    ├── db.py               # SQLite 连接、表结构与事务
    ├── errors.py           # 约定错误类型与机器码
    └── cli.py              # 可选命令行入口（与 HTTP 共用业务方法）
```

## 本地运行（不使用 Docker 时）

```bash
cd code
export COURSE_BOOTSTRAP_TOKEN="$(python3 -c 'import secrets; print(secrets.token_urlsafe(32))')"
DATA_DIR=/tmp/market-data PORT=8080 python3 -m app.main
```

## Docker 构建与运行

```bash
docker build --platform linux/amd64 --network=none --pull=false -t lab5:local .
# 新建命名卷后把卷根目录设为可写（评测机会自动执行等价初始化）
docker volume create course-data
docker run --rm --network=none --user 0:0 \
  --mount source=course-data,target=/data \
  --entrypoint /bin/chmod lab5:local 1777 /data
docker run -d --name course-lab -p 127.0.0.1:8080:8080 \
  --mount source=course-data,target=/data \
  -e COURSE_BOOTSTRAP_TOKEN lab5:local
curl -i http://127.0.0.1:8080/v1/ready
```

## 已实现接口

- `GET /v1/ready`
- `POST /v1/bootstrap`
- `POST /v1/accounts`
- `GET /v1/accounts`（admin）
- `POST /v1/auth/login`
- `POST /v1/auth/logout`
- `GET /v1/me`
- `PUT /v1/accounts/{accountId}/access`（admin）
- `POST /v1/item`（admin）
- `GET /v1/item`、`GET /v1/item?id=...`（admin / buyer / seller）
- `PATCH /v1/item?id=...`（admin）
- `DELETE /v1/item?id=...`（admin）

## 关键约定

- 受保护接口顺序：Bearer 令牌（401）→ 调用人权限（403）→ 参数/正文校验（400/415/422）→ 处理请求。
- 错误响应统一为 `{"code": "...", "message": "..."}`；401 受保护接口带 `WWW-Authenticate: Bearer`，
  登录失败带 `WWW-Authenticate: CourseLogin realm="common-v1"`。
- 业务记录在内部对应商品 `Product`：`value` 为商品标价（单位分）；新增时服务端补齐默认卖家（当前管理员）、
  商品名称、分类、描述与上架状态；修改仅更新标价，保留 ID 与其余业务关联。
- 初始化标记、账号、会话与商品记录全部持久化在 `/data/market.db`，容器删除重建并复用数据卷后仍可读回。
