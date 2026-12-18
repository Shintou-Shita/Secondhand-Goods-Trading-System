# 模糊测试（Jazzer / JVM）

- 被测项目：拾光集市 campus-market 1.0.0（Java 17）
- 工具：Jazzer 0.30.0（`jazzer-junit` + JUnit 5，Linux x86_64）
- 模糊目标：`CatalogSearchFuzzTest#searchWithNullableCampus(String keyword, String campusText, byte selector)`，对 `CatalogService.search` 的商品组合查询入口进行随机输入测试；当 `selector % 5 == 0` 时传入 `campus = null`，覆盖可选筛选项为空的分支。
- 依赖：`lib/campus-market-1.0.0.jar` 为修复后的项目构建产物（与 `project/` 源码一致）。
- 运行方式（JDK 21）：
  - 修复前发现崩溃：`JAZZER_FUZZ=1 mvn -B -o test`（见 `fuzz-before-fix.log`）
  - 修复后回归验证：`mvn -B -o test`（见 `fuzz-regression-after-fix.log`）
  - 修复后模糊验证：`JAZZER_FUZZ=1 mvn -B -o test`（见 `fuzz-after-fix.log`）
- 崩溃用例：`crashes/crash-empty-input.bin`（0 字节，对应 keyword="", campusText="", selector=0），完整信息见 `crash-cases.json` 与 `surefire-before-fix.txt`。
