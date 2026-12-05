# 主动植入缺陷清单与三工具检出对比

为客观评估各分析工具的检出能力与盲区，在独立临时实验分支 `exp/lab4-injected-bugs`（基于 `task/lab4-analysis-test-fix`，不合入 `main`）上向项目核心类植入 5 个不同类型的典型 Java 缺陷，在不提示植入位置的前提下分别运行 SpotBugs + FindSecBugs、PMD 7.7.0 与 LLM 独立审计。

## 1. 植入缺陷清单

| 编号 | 缺陷类型（CWE） | 植入文件与行号 | 植入方式（简要） |
|---|---|---|---|
| **INJ-1** | 空指针解引用（`CWE-476`） | `code/src/main/java/edu/nju/workshop/activity/ActivityQuery.java:27` | 将 `if (keyword == null)` 改为 `if (keyword == null && keyword.isEmpty())`，传入 `null` 时必然解引用空指针 |
| **INJ-2** | 文件流资源泄漏（`CWE-404`/`775`） | `code/src/main/java/edu/nju/workshop/statistics/CsvWriter.java:32` | 新增 `writeToFile(File)`，打开 `FileOutputStream` 写入后未关闭流 |
| **INJ-3** | SQL 注入（`CWE-89`） | `code/src/main/java/edu/nju/workshop/activity/ActivityQueryRepository.java:88` | 将参数化 `a.name LIKE ?` 改为直接拼接 `" AND a.name LIKE '%" + query.keyword() + "%'"` |
| **INJ-4** | 字符串引用比较误用（`CWE-597`） | `code/src/main/java/edu/nju/workshop/activity/Availability.java:27` | 新增 `if (normalized == "open") return OPEN;` 用 `==` 替代值比较 |
| **INJ-5** | 业务差一错误导致超卖（`CWE-193`/`840`） | `code/src/main/java/edu/nju/workshop/registration/RegistrationService.java:74` | 将满额判定 `registered >= capacity` 改为 `registered > capacity`，允许超卖 1 名额且误拒合法候补 |

## 2. 三工具检出结果对照

| 编号 | 缺陷类型 | SpotBugs + FindSecBugs | PMD 7.7.0 | LLM 独立审计 |
|---|---|---|---|---|
| **INJ-1** | 空指针解引用 (`CWE-476`) | **检出**（`NP_ALWAYS_NULL` / `NP_LOAD_OF_KNOWN_NULL_VALUE`） | **检出**（`BrokenNullCheck`） | **检出**（F-01，并推断出 `GET /workshops` 返回 500） |
| **INJ-2** | IO 资源泄漏 (`CWE-404`/`775`) | **检出**（`OS_OPEN_STREAM` / `OBL_UNSATISFIED_OBLIGATION`） | **检出**（`CloseResource`） | **检出**（F-04，并指出 Windows 文件锁与句柄耗尽风险） |
| **INJ-3** | SQL 注入 (`CWE-89`) | **告警重叠/未定位到根因行**（见下方注） | **漏报** | **检出**（F-02，精准定位第 88 行与绕过 `like()` 转义） |
| **INJ-4** | 字符串 `==` 比较 (`CWE-597`) | **检出**（`ES_COMPARING_STRINGS_WITH_EQ`） | **检出**（`UseEqualsToCompareStrings` / `CompareObjectsWithEquals`） | **检出**（F-03，指出堆字符串与常量池差异） |
| **INJ-5** | 名额超卖差一错误 (`CWE-193`) | **漏报** | **漏报** | **检出**（F-05，同时推断出剩余名额为 `-1` 及候补被 409 误拒） |
| **合计检出** | — | **3/5 明确新增检出**（含 1 项与既有误报重叠） | **3/5** | **5/5** |

> **关于 INJ-3 的重要观察（告警疲劳现象）**：原项目中 `ActivityQueryRepository.java` 第 49、61、75 行已因动态拼装固定 `WHERE` 子句被 FindSecBugs 误报为 `SQL_INJECTION_SPRING_JDBC`。植入真实 SQL 注入（第 88 行）后，SpotBugs/FindSecBugs 仅继续在这三处查询调用点报出完全相同的告警，**既没有新增告警数，也没有定位到第 88 行的真实污点注入点**。这直观暴露了高误报率工具在真实工程中会掩盖新引入的高危漏洞。
