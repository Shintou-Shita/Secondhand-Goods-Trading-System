# 集成测试记录

- 测试类：`IntegrationWorkflowTest`（位于 `project/src/test/java/com/campus/market/service/`）
- 集成策略：自顶向下，以 `Marketplace` 门面为入口驱动完整业务用例
- 覆盖模块（8 个 ≥ 5 个）：AuthService、CatalogService、ReviewService、ReservationService、ReportService、NotificationService、StatisticsService、AuditService
- 验证流程：注册买家 → 创建商品草稿 → 提交审核 → 管理员通过 → 预约 → 卖家确认 → 买家完成（商品已售出）→ 站内通知已读 → 举报并确认违规下架 → 卖家统计核对 → 管理员日志查询
- 运行结果：1 个集成测试通过；与全部 81 个测试一起在 `./mvnw -B clean verify` 中通过。
