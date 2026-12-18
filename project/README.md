# 拾光集市 · 校园二手交易平台

软件工程实验三的 Java 实现。系统面向校园二手交易场景，提供买家、卖家、管理员三类角色的桌面端应用，覆盖商品发布与审核、组合查询、预约交易、举报处置、站内通知、经营统计和操作日志等流程。

## 1. 技术栈

| 层次 | 技术 |
| --- | --- |
| 语言 | Java 17 |
| 构建 | Maven 3.9+（附 Maven Wrapper） |
| 桌面界面 | Java Swing |
| 持久化 | JSON 单文件 + Gson，原子替换写入 |
| 测试 | JUnit 5 |
| 代码规范 | Google Java Style + Checkstyle 14.4.0 + google-java-format 1.37.0 |
| 覆盖率 | JaCoCo 0.8.14 |

## 2. 运行环境

- JDK 17 或更高版本（开发与验证使用 JDK 21）
- 无需数据库或应用服务器
- 需要图形桌面环境（Windows、macOS 或带 X11/Wayland 的 Linux）

## 3. 构建与运行

```bash
# 在 code 目录执行
./mvnw clean verify
# 运行可执行 jar
java -jar target/campus-market-1.0.0.jar
```

Windows 使用 `mvnw.cmd`。首次运行会在当前目录创建 `data/market.json` 并写入演示数据。可通过系统属性指定数据文件：

```bash
java -Dmarket.data=/path/to/market.json -jar target/campus-market-1.0.0.jar
```

删除 `data/market.json` 后重新启动即可恢复演示数据。

## 4. 演示账号

| 角色 | 用户名 | 密码 | 说明 |
| --- | --- | --- | --- |
| 管理员 | `admin` | `admin123` | 审核、举报处理、停用卖家、日志查询 |
| 卖家 | `linxiao` | `seller123` | 商品工作台、预约管理、经营统计 |
| 卖家 | `chenyu` | `seller123` | 另一位卖家，含已售出商品 |
| 买家 | `xiaobei` | `buyer123` | 已有一条待确认预约 |
| 买家 | `zhouzhou` | `buyer123` | 有交易完成记录和举报记录 |

## 5. 主要功能

### 买家

- 关键词、分类、价格区间、成色、校区组合筛选与分页
- 商品详情、发起预约、查看本人预约、取消预约、确认交易完成
- 查看审核、预约、举报、账号等站内通知并标记已读

### 卖家

- 新建商品草稿、编辑、提交审核、下架、重新提交
- 已发布商品直接修改描述和图片，保存修改前后的版本记录
- 确认、拒绝、取消预约；查看经营统计
- 查看本人商品的所有状态和审核驳回理由

### 管理员

- 待审核商品通过 / 驳回（驳回必须填写理由）
- 举报驳回 / 确认违规；停用卖家并级联下架商品、取消预约
- 商品总览、操作日志按时间/操作人/对象/动作查询
- 日志只追加，不提供修改和删除入口

## 6. 目录结构

```
code/
├── pom.xml
├── mvnw / mvnw.cmd
├── config/checkstyle/checkstyle.xml
└── src/
    ├── main/java/com/campus/market/
    │   ├── App.java                  # Swing 入口
    │   ├── Marketplace.java          # 应用门面 + 演示数据
    │   ├── domain/                   # 实体、枚举、值对象
    │   ├── exception/                # 业务异常
    │   ├── infrastructure/           # JSON 存储、密码哈希、时间源
    │   ├── service/                  # 认证、商品、审核、预约、举报、统计、日志
    │   ├── ui/                       # Swing 界面
    │   └── tools/                    # 无显示器截图工具
    └── test/java/com/campus/market/  # JUnit 5 单元测试
```

## 7. 质量检查

```bash
./mvnw test                 # 运行 81 个单元/集成测试
./mvnw checkstyle:check     # Google Java Style 检查（0 violations）
./mvnw clean verify         # 测试 + Checkstyle + 打包 + JaCoCo 报告
```

JaCoCo 报告生成于 `target/site/jacoco/index.html`。当前服务层行覆盖率约 87.85%，Validators 行/分支覆盖率均为 100%。

实验四的 CI 工作流定义在 `.github/workflows/ci.yml`；静态分析与测试记录位于上一级 `analyze/` 与 `test/` 目录。

无显示器环境下可生成界面截图：

```bash
java -Djava.awt.headless=true -cp target/campus-market-1.0.0.jar \
  com.campus.market.tools.ScreenshotGenerator ../screenshots
```

## 8. 设计与实现说明

- 领域模型与实验二 UML 类图保持一致：`User` 继承出 `Buyer`、`Seller`、`Admin`；`Product` 聚合 `ProductImage`，并关联 `ReviewTask`、`Reservation`、`Report`、`ProductRevision`。
- 应用层采用模块化单体思路：`Marketplace` 统一组装 `AuthService`、`CatalogService`、`ReviewService`、`ReservationService`、`ReportService`、`StatisticsService`、`NotificationService`、`AuditService`。
- 业务写操作在 `synchronized (data)` 临界区内同时更新关联对象，最后一次性保存 JSON 快照；查询使用分页与稳定排序。
- 密码使用 PBKDF2-HMAC-SHA256 加随机盐保存，数据库/JSON 中不出现明文。连续 5 次密码错误锁定 30 分钟，会话 30 分钟无操作失效。
- 预约创建依赖“同一商品最多一条有效预约”的同步校验，200 并发预约测试中恰好 1 个请求成功。
- 已发布商品修改描述/图片会写 `ProductRevision`；关键字段（标题、价格、分类、成色、校区）必须先下架才能修改并重新审核。
- 违规处置区分未售出与已售出商品：未售出商品转“违规下架”并取消有效预约；已售出商品保持“已售出”，仅增加违规标记并隐藏。
- 站内通知通过 `eventKey` 去重，重复事件不会重复插入。

## 9. 提交说明

本目录为实验三提交包中的 `code` 部分；`UML` 与截图位于上一级目录。按课程要求，本交付环境未执行任何 Git 命令，也未包含 `.git` 目录；`.gitignore` 已准备好，供后续在个人本地仓库中初始化或推送时使用。
