# 单元测试记录

- 测试框架：JUnit 5（junit-jupiter 5.14.5）+ Maven Surefire 3.6.1
- 运行命令：`./mvnw -B clean verify`（JDK 21）
- 结果：共 81 个测试，全部通过（Failures: 0, Errors: 0, Skipped: 0），Checkstyle 0 violations。
- 子功能选择：`Validators` 输入校验工具（14 条用例，语句行覆盖率 16/16 = 100%，分支覆盖率 16/16 = 100%）。
- 缺陷回归测试：`DefectRegressionTest`（5 条）+ `JsonDataStoreTest`（1 条）覆盖 D1–D6 修复点。
- 完整日志：`mvn-verify.log`；Surefire 报告：`surefire-reports/`；覆盖率报告：`../coverage/jacoco-report/index.html`。
