# 大语言模型代码分析 Prompt

> 归档目录沿用实验模板中的 `ChatGPT` 名称。本实验实际使用 OpenCode 环境中的 DeepSeek V4.1 Flash（大语言模型）辅助分析，人工复核后记录结果。

```text
你是一名资深 Java 安全与可靠性审查工程师。请审查以下“拾光集市”校园二手交易平台（Java 17，
Maven，Swing + Gson + JSON 文件存储）的关键模块代码，重点寻找会导致运行时崩溃、数据损坏、
资源泄漏、并发错误、权限绕过或业务规则偏差的缺陷。

审查范围：
- infrastructure/JsonDataStore.java（JSON 持久化）
- service/CatalogService.java（商品草稿、查询、校验）
- service/ReservationService.java（预约事务与状态机）
- service/AuthService.java、PasswordHasher.java（认证与密码存储）
- service/ReportService.java、ReviewService.java、AuditService.java

输出要求：
1. 每条发现给出：文件、行号、代码片段、CWE 类型、缺陷名称、触发条件与修复建议。
2. 区分“确定缺陷”和“需要进一步验证的怀疑项”。
3. 不要报告纯代码风格问题；对并发、安全性的判断必须结合 synchronized(data) 事务边界、
   MessageDigest.isEqual、PBKDF2 等现有实现进行核实，避免臆测。
4. 最多列出 10 条最重要的发现，并说明你检查过但认为安全的点。
```

人工复核时逐条对照源码、现有单元测试与 Jazzer 模糊测试结果，剔除工具误报并在
`true_positive.json` / `false_positive.json` 中记录。
