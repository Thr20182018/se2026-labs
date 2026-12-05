# 主动植入缺陷清单与多工具检出对比

为客观评估三类核心分析工具（**SpotBugs + FindSecBugs**、**LLM 独立盲审**、**Z3 4.13.4 形式化验证**；外加 **PMD 7.7.0** 作为补充静态分析对照）的检出能力与盲区，在独立临时实验分支 `exp/lab4-injected-bugs` 上向项目核心类植入 5 个不同类型的典型 Java 缺陷（不合入 `main`），在不提示植入位置的前提下分别运行各工具。

## 1. 植入缺陷清单

| 编号 | 缺陷类型（CWE） | 植入文件与行号 | 植入方式（简要） |
|---|---|---|---|
| **INJ-1** | 空指针解引用（`CWE-476`） | `code/src/main/java/edu/nju/workshop/activity/ActivityQuery.java:27` | 将 `if (keyword == null)` 改为 `if (keyword == null && keyword.isEmpty())`，传入 `null` 时必然解引用空指针 |
| **INJ-2** | 文件流资源泄漏（`CWE-404`/`775`） | `code/src/main/java/edu/nju/workshop/statistics/CsvWriter.java:32` | 新增 `writeToFile(File)`，打开 `FileOutputStream` 写入后未关闭流 |
| **INJ-3** | SQL 注入（`CWE-89`） | `code/src/main/java/edu/nju/workshop/activity/ActivityQueryRepository.java:88` | 将参数化 `a.name LIKE ?` 改为直接拼接 `" AND a.name LIKE '%" + query.keyword() + "%'"` |
| **INJ-4** | 字符串引用比较误用（`CWE-597`） | `code/src/main/java/edu/nju/workshop/activity/Availability.java:27` | 新增 `if (normalized == "open") return OPEN;` 用 `==` 替代值比较 |
| **INJ-5** | 业务差一错误导致超卖（`CWE-193`/`840`） | `code/src/main/java/edu/nju/workshop/registration/RegistrationService.java:74` | 将满额判定 `registered >= capacity` 改为 `registered > capacity`，允许超卖 1 名额且误拒合法候补 |

## 2. 三类核心工具（+ PMD 补充）检出结果对照

| 编号 | 缺陷类型 | SpotBugs + FindSecBugs（静态分析） | LLM 独立盲审（大模型） | Z3 4.13.4（形式化验证） | *(补充对照)* PMD 7.7.0 |
|---|---|---|---|---|---|
| **INJ-1** | 空指针解引用 (`CWE-476`) | **检出**（`NP_ALWAYS_NULL`） | **检出**（F-01，推导出 `GET /workshops` 500） | 不在算术模型范围 | **检出**（`BrokenNullCheck`） |
| **INJ-2** | IO 资源泄漏 (`CWE-404`/`775`) | **检出**（`OS_OPEN_STREAM` / `OBL`） | **检出**（F-04，指出文件锁与句柄耗尽） | 不在算术模型范围 | **检出**（`CloseResource`） |
| **INJ-3** | SQL 注入 (`CWE-89`) | **告警重叠/未定位根因行**（见下注） | **检出**（F-02，精准定位第 88 行与绕过 `like()`） | 不在算术模型范围 | **漏报** |
| **INJ-4** | 字符串 `==` 比较 (`CWE-597`) | **检出**（`ES_COMPARING_STRINGS_WITH_EQ`） | **检出**（F-03，指出堆对象与常量池差异） | 不在算术模型范围 | **检出**（`UseEqualsToCompareStrings`） |
| **INJ-5** | 名额超卖差一错误 (`CWE-193`) | **漏报** | **检出**（F-05，推导出超卖与候补被 409 误拒） | **检出**（给出数学反例 `capacity=0, registered=0 -> afterRegister=1`） | **漏报** |
| **合计检出** | — | **3/5 明确新增检出**（+1 重叠） | **5/5** | **1/1 建模范围内全命中**（另在原版检出 2 处 32 位分页溢出） | **3/5** |

> **关于 INJ-3 的重要观察（告警疲劳现象）**：原项目中 `ActivityQueryRepository.java` 第 49、61、75 行已因动态拼装固定 `WHERE` 子句被 FindSecBugs 误报为 `SQL_INJECTION_SPRING_JDBC`。植入真实 SQL 注入（第 88 行）后，SpotBugs/FindSecBugs 仅继续在这三处查询调用点报出完全相同的告警，**既没有新增告警数，也没有定位到第 88 行的真实污点注入点**。这直观暴露了高误报率静态工具在实际工程中可能淹没新引入的高危漏洞。
