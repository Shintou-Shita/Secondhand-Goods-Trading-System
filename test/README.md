# 软件测试记录说明

- `unit/`：单元测试源码副本、运行日志与 Surefire 报告；`Validators` 子功能 14 条用例、行/分支覆盖率 100%。
- `integration/`：集成测试源码副本与说明；1 组自顶向下集成测试贯通 8 个服务模块。
- `fuzz/`：Jazzer 模糊测试工程、崩溃用例 `crashes/crash-empty-input.bin`、`crash-cases.json`、修复前后日志。
- `coverage/`：JaCoCo 覆盖率摘要与完整 HTML/CSV/XML 报告。
- `ci/`：`.github/workflows/ci.yml` 副本、本地等效执行日志与截图（按作业要求未执行 Git 操作，未推送到远程仓库）。
- `fixes/`：缺陷修复对照表 `fixes.json`（D1–D7，含修复前后代码）。
