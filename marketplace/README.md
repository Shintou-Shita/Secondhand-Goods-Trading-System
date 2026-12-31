# 拾光集市 · 校园二手交易平台（最终整合版）

拾光集市是《软件工程》课程实验一至实验五的最终整合成果：把前序实验的需求、UML 设计、Java 桌面端业务流程、软件分析测试成果与实验五 HTTP API / Docker 容器化整合为一个**可直接使用的全栈 Web 软件**。

- 后端：Python 3.12 **仅标准库**（`http.server`、`sqlite3`、`hashlib`、`hmac`、`secrets`、`decimal` 等），无第三方依赖
- 前端：原生 HTML / CSS / JavaScript 单页应用，无外部 CDN，离线可用
- 存储：SQLite，数据文件位于 `/data/market.db`（支持 Docker 数据卷持久化）
- 部署：单个 Docker 镜像，默认监听 `0.0.0.0:8080`
- 兼容：保留实验五公共 API（`/v1/*` 共 13 项操作与 `common-v1` 契约），离线公开评测器仍可 6/6 通过

## 1. 功能总览

| 角色 | 功能 |
| --- | --- |
| 游客 | 浏览、搜索、筛选已发布商品，查看商品详情；使用初始化令牌完成首次空库初始化 |
| 买家（自助注册默认角色） | 搜索筛选商品、查看详情、预约商品（留言）、取消预约、确认交易完成、举报商品、查看预约与消息通知 |
| 卖家（管理员在后台授权） | 创建商品草稿 / 编辑、提交审核、下架、重新提交、删除草稿或驳回商品、确认/拒绝/取消预约、查看商品与经营统计、消息通知、举报商品 |
| 管理员（平台预置） | 审核商品（通过 / 驳回并填写理由）、查看全部商品、处理举报（驳回 / 确认违规并下架）、管理账号角色与启停（停用卖家级联下架商品并取消预约）、查看平台统计与只追加的操作日志 |

商品状态机：`草稿 → 待审核 → 已发布 / 审核未通过`，`已发布 → 已预约 → 已售出`，以及 `已发布 → 已下架`、`待审核/已发布/已预约 → 违规下架`。已发布商品修改标题、价格、分类、成色、校区前必须先下架并重新提交审核，描述可直接修改。

## 2. 快速开始（Docker，推荐）

```bash
cd marketplace

# 1) 构建镜像（纯标准库，无第三方依赖，可离线构建）
docker build --platform linux/amd64 --network=none --pull=false -t shiguang-market:latest .

# 2) 生成初始化令牌并启动容器（首次使用全新数据卷）
export COURSE_BOOTSTRAP_TOKEN="$(python3 -c 'import secrets; print(secrets.token_urlsafe(32))')"
docker volume create shiguang-data
docker run --rm --network=none --user 0:0 \
  --mount source=shiguang-data,target=/data \
  --entrypoint /bin/chmod shiguang-market:latest 1777 /data
docker run -d --name shiguang-market -p 127.0.0.1:8080:8080 \
  --mount source=shiguang-data,target=/data \
  -e COURSE_BOOTSTRAP_TOKEN shiguang-market:latest

# 3) 浏览器打开
#    http://127.0.0.1:8080/
```

首次打开页面会进入“初始化拾光集市”引导页：输入启动容器时设置的 `COURSE_BOOTSTRAP_TOKEN`，设置管理员用户名与密码（用户名默认 `course_admin`，密码至少 8 位），即可创建唯一的业务管理员并自动进入系统。

### 一键写入演示数据（可选）

初始化完成后（或允许 CLI 使用环境变量中的初始化令牌自动创建 `admin/admin123`），可执行：

```bash
docker exec -e DATA_DIR=/data shiguang-market python3 -m app.cli seed-demo
```

会创建演示账号并写入商品、待审核商品、草稿与一条待确认预约：

| 角色 | 用户名 | 密码 | 说明 |
| --- | --- | --- | --- |
| 管理员 | `admin` | `admin123` | 若尚未初始化则自动创建；初始管理员 |
| 卖家 | `linxiao` | `seller123` | 拥有 5 件已发布商品、1 件待审核、1 件草稿 |
| 买家 | `xiaobei` | `buyer123` | 已预约第一件商品（待确认） |

> 以上仅为本地演示账号，请勿在真实环境使用弱密码；正式使用时通过页面初始化自己的管理员密码。

## 3. 本地直接运行（不使用 Docker）

```bash
cd marketplace
export COURSE_BOOTSTRAP_TOKEN="$(python3 -c 'import secrets; print(secrets.token_urlsafe(32))')"
DATA_DIR=/tmp/shiguang-data PORT=8080 python3 -m app.main
# 浏览器访问 http://127.0.0.1:8080/
```

也可以运行命令行入口（与 HTTP 共用业务层 `MarketService`）：

```bash
DATA_DIR=/tmp/shiguang-data python3 -m app.cli register alice "Alice"
DATA_DIR=/tmp/shiguang-data python3 -m app.cli seed-demo
DATA_DIR=/tmp/shiguang-data python3 -m app.cli list-items
```

## 4. 使用流程示例

1. **初始化**：首次打开页面 → 输入初始化令牌 → 创建管理员 → 自动登录。
2. **授权卖家**：管理员进入「管理后台 → 账号管理」，将某个已注册账号角色改为 `seller` 并保存（或直接执行 `seed-demo` 使用演示卖家）。
3. **卖家发布**：卖家登录 →「卖家工作台」→ 发布新商品 → 提交审核（也可保存草稿）。
4. **管理员审核**：管理员进入「管理后台 → 商品审核」→ 通过或驳回并填写理由；通过后商品出现在二手市场。
5. **买家预约**：买家（或游客登录后）在「二手市场」搜索商品 → 打开详情 → 立即预约并留言；商品状态变为“已预约”。
6. **线下交易**：卖家在「卖家工作台 → 预约管理」确认预约；买家在「我的预约」确认已完成交易，商品变为“已售出”。
7. **举报与治理**：买家/卖家可举报非本人商品；管理员在「举报处理」驳回或确认违规，系统会自动下架商品、取消有效预约、发送通知并记录操作日志。
8. **账号治理**：管理员可调整账号角色与启停；停用卖家会级联下架其待审核/已发布/已预约商品并取消有效预约。

## 5. API 说明

### 5.1 实验五公共 API（`common-v1`，保持兼容）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/v1/ready` | 就绪检查，返回 `ready/contract/project/initialized` |
| POST | `/v1/bootstrap` | 使用初始化令牌创建唯一初始管理员 |
| POST | `/v1/accounts` | 注册普通账号（默认角色 `buyer`） |
| GET | `/v1/accounts` | 管理员读取账号列表（按 ID ASCII 升序） |
| POST | `/v1/auth/login` | 登录获取 Bearer 令牌 |
| POST | `/v1/auth/logout` | 登出并撤销当前令牌 |
| GET | `/v1/me` | 查询当前登录身份 |
| PUT | `/v1/accounts/{id}/access` | 管理员调整账号角色与状态，变更即撤销旧令牌 |
| POST / GET / PATCH / DELETE | `/v1/item` | 实验五业务记录接口（`value` 为整数分，支持 `990.0`、`1e3` 等 JSON integer 语义） |

受保护接口统一顺序：Bearer 令牌（401）→ 角色权限（403）→ 查询参数/正文校验（400/415/422）→ 业务处理（404/409）。

### 5.2 最终整合版 Web API

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/meta` | 公开 | 分类、成色、校区、举报原因等前端元数据 |
| GET | `/api/products` | 公开 | 商品搜索筛选（`keyword/category/campus/condition/minPrice/maxPrice/sort/page/pageSize`，价格单位为分） |
| GET | `/api/products/{id}` | 公开/登录 | 商品详情（已下架/违规/已售出对非本人隐藏） |
| POST | `/api/products` | 卖家 | 发布商品（`action=draft/submit`） |
| PATCH | `/api/products/{id}` | 卖家（本人） | 修改商品（已发布仅可直接改描述） |
| DELETE | `/api/products/{id}` | 卖家（本人） | 删除草稿或审核未通过商品 |
| POST | `/api/products/{id}/submit` / `withdraw` | 卖家（本人） | 提交审核 / 下架 |
| GET | `/api/seller/products` / `/api/seller/stats` | 卖家 | 我的商品 / 经营统计 |
| POST | `/api/products/{id}/reservations` | 买家 | 预约商品 |
| GET | `/api/reservations` | 登录 | 按角色查看自己相关预约（管理员看全部） |
| POST | `/api/reservations/{id}/confirm` / `reject` / `cancel` / `complete` | 见业务规则 | 确认 / 拒绝 / 取消 / 确认完成预约 |
| POST | `/api/products/{id}/reports` | 买家/卖家 | 举报商品（同一商品不能重复待处理举报、不能举报自己） |
| GET | `/api/reports` | 管理员 | 举报列表（可按状态筛选） |
| POST | `/api/reports/{id}/handle` | 管理员 | 驳回举报 / 确认违规并处理商品 |
| GET | `/api/notifications` | 登录 | 消息通知列表与未读数 |
| POST | `/api/notifications/{id}/read` / `read-all` | 登录 | 标记已读 / 全部已读 |
| GET | `/api/admin/stats` / `/api/admin/products` / `/api/admin/logs` | 管理员 | 平台统计 / 全部 Web 商品 / 操作日志 |
| POST | `/api/admin/products/{id}/review` | 管理员 | 商品审核（`approve` / `reject` + `reason`） |

## 6. 目录结构

```text
marketplace/
├── Dockerfile
├── .dockerignore
├── requirements.txt          # 仅注释：无第三方依赖
├── README.md
├── wheels/README.md
├── app/
│   ├── main.py               # 入口：python -m app.main，监听 0.0.0.0:8080
│   ├── http_api.py           # 路由、静态文件、/v1 公共 API 与 /api Web API
│   ├── service.py            # MarketService 业务核心（账号、商品、审核、预约、举报、通知、统计、日志）
│   ├── validation.py         # JSON 解析、字段与金额校验（Decimal）
│   ├── security.py           # PBKDF2-HMAC-SHA256 密码哈希、随机令牌、常量时间比较
│   ├── db.py                 # SQLite 表结构、自动迁移、事务与唯一约束
│   ├── errors.py             # 统一错误类型
│   ├── cli.py                # 命令行入口（register / list-items / seed-demo）
│   └── web/
│       ├── index.html        # 单页应用入口
│       ├── styles.css        # 响应式样式
│       └── app.js            # 前端交互逻辑
└── tests/
    └── test_app.py           # 标准库 unittest 端到端测试
```

## 7. 测试

```bash
cd marketplace
PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s tests -v
```

测试覆盖：空库初始化、账号注册/角色提升/停用、卖家商品草稿→审核→发布→下架→驳回、买家预约→确认→完成、取消预约恢复在售、举报与违规下架、通知已读、经营统计、操作日志、权限拒绝、停用卖家级联处理、静态页面服务以及实验五错误约定。

## 8. 数据与安全

- 密码使用 PBKDF2-HMAC-SHA256（100000 次迭代）+ 每账号 16 字节随机盐，数据库不保存明文密码。
- 登录令牌为 43 字符随机 Base64URL 值，数据库仅保存 SHA-256 摘要；登出、角色/状态变化、停用账号均会撤销令牌。
- 初始化令牌只从环境变量 `COURSE_BOOTSTRAP_TOKEN` 读取，不写入代码、镜像或数据库；未配置时初始化为 401。
- 前端所有动态文本均做 HTML 转义；不使用 `innerHTML` 拼接未转义的用户输入。
- `/v1/item` 仅管理实验五接口创建的数据（`source = 'api'`），Web 商品（`source = 'web'`）通过 `/api/products` 管理，互不泄露草稿等非公开状态。
- 数据存储在 `/data/market.db`（WAL 模式），删除重建容器复用数据卷后账号、商品、预约、举报、通知、日志均保留。
- 初始管理员与当前登录账号不可被权限接口修改；停用卖家在同一事务内级联下架商品、取消有效预约并写入日志与通知。
