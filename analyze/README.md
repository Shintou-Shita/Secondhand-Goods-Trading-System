# 软件分析结果归档说明

本目录记录对“修复前植入缺陷快照”的分析结果；行号与代码片段均对应分析前版本。最终修复后的源码见 `project/`，修复对照见 `test/fixes/fixes.json`。

- `SpotBugs/`：工具 SpotBugs Maven Plugin 4.10.5.0（effort=Max，threshold=Low）。
  - 命令：`./mvnw -B com.github.spotbugs:spotbugs-maven-plugin:4.10.5.0:spotbugs -Dspotbugs.effort=Max -Dspotbugs.threshold=Low -Dspotbugs.failOnError=false`
  - 原始报告：`spotbugsXml.xml`（98 条）；记录：`true_positive.json`、`false_positive.json`。
- `PMD/`：工具 maven-pmd-plugin 3.28.0 / PMD 7.17.0，规则集见 `project/config/pmd/ruleset.xml`。
  - 命令：`./mvnw -B org.apache.maven.plugins:maven-pmd-plugin:3.28.0:pmd`
  - 原始报告：`pmd.xml`（188 条）；记录：`true_positive.json`、`false_positive.json`。
- `ChatGPT/`：大语言模型分析归档（模板名 ChatGPT；实际使用 DeepSeek V4.1 Flash）。
  - `prompt.md`：分析 Prompt；`analysis.md`：结果摘要；`true_positive.json`、`false_positive.json`：人工复核后的记录。
