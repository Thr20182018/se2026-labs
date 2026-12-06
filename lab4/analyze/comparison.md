# 软件分析工具能力对比与误报分析（2.1 融合定稿版）

## 1. 三类核心分析工具（+ PMD 补充对照）概览

| 工具 | 工具类别与分析机制 | 原项目原始结果 | 核心真实缺陷（TP） | 典型误报（FP）主导类型 | 误报特征判断 |
|---|---|---|---|---|---|
| **SpotBugs 4.8.6 + FindSecBugs 1.13.0** | 静态分析（编译后字节码数据流 + 安全规则） | 111 条（含 32 条 `SPRING_ENDPOINT` 信息提示） | `ActivityManagementRepository` / `RegistrationRepository` 的 `PreparedStatement` 异常边资源泄漏（`OBL`）、`RegistrationRepository.activityPublished()` 空值解引用风险（`CWE-476`）、自动拆装箱（`BX`）、不可序列化异常字段（`SE_BAD_FIELD`）；植入检出 INJ-1/2/4 | `EI_EXPOSE_REP`/`REP2` (41 条)、`SQL_INJECTION_SPRING_JDBC`/`JDBC` (17 条)、`REDOS` (5 条)、`SPRING_CSRF_UNRESTRICTED_REQUEST_MAPPING` (1 条)；另对无 `GROUP BY` 的 `SELECT COUNT(*)` 报空指针拆箱（SQL 聚合语义下永不返回 null） | **误报率高**（排除信息提示后，约 75%~80% 为框架或跨方法精度不足导致的误报） |
| **LLM 独立审计（Gemini 只读上下文）** | 大语言模型（全项目 8 模块盲审 + 植入盲测） | 12 条（原项目）+ 6 条（植入盲测） | InnoDB `REPEATABLE_READ` 间隙锁死锁（`CWE-833`）、定时任务队头阻塞与审计缺失（`CWE-755`）、`RegistrationAdmission.end` / `resize` 空指针防御缺失（`CWE-476`）、认证前过滤器在途凭据饥饿（`CWE-400`）；植入盲测 **5/5 全中** | 终态重复报名返回 200（忽略既有测试契约）、本地 HTTP 演示环境要求强制 `cookie.secure`、`V002__demo.sql` 演示脚本误判为硬编码生产凭据、自行追加未定义的最早签到时间 | **误报率中等（原项目约 4~5/12），隐蔽性强**：主要源于脱离项目测试契约与本地教学部署上下文 |
| **Z3 4.13.4 SMT 求解器** | 形式化验证（Java 32 位整数算术与业务不变量约束求解） | 3 条形式化性质（原版 1 违例 2 证明；植入版 2 违例 1 证明） | **原版真实 32 位整型溢出**（`QueryPage.java:13` 与 `ActivityQueryRepository.java:51`，数学反例 `total=2147483647 -> pages=-268435455`、`CWE-190`）；**植入版 INJ-5 超卖**（反例 `capacity=0, registered=0 -> afterRegister=1`、`CWE-193`） | **0 条**（严格按 Java 类型域与业务前置不变量建模，所有 `sat` 反例均可构造） | **样本误报率 0%**；但覆盖面受限于可符号化建模的纯逻辑/数值表达式，建模欠约束时才会产生伪反例 |
| *(补充对照)* **PMD 7.7.0** | 静态分析（Java 源码 AST 语法树 + 轻量规则） | 45 条 | `PreserveStackTrace` (6 处)、`LiteralsFirstInComparisons` (1 处)；植入检出 INJ-1/2/4 | `UseConcurrentHashMap` (3 处)、`UnusedFormalParameter` (2 处)、`AvoidStringBufferField` (1 处) | 误报主要来自无逃逸分析的并发/生命周期规则，且缺乏污点追踪（漏报 SQL 注入） |

## 2. 误报产生的根本原因分析

1. **框架与数据库语义缺失（SpotBugs / PMD）**：
   - Spring 构造器注入（`EI_EXPOSE_REP2`）、Spring Security 内部转发 403 页面（`SPRING_CSRF_UNRESTRICTED_REQUEST_MAPPING`）、`RowMapper` 回调形参（`UnusedFormalParameter`）均属框架契约，通用静态规则无法识别；
   - 无 `GROUP BY` 的 SQL `SELECT COUNT(*)` 在数据库语义下必返回非空数值，SpotBugs 仅看 `JdbcTemplate.queryForObject` 的可空签名而产生误报。
2. **跨过程污点与逃逸分析精度不足（SpotBugs / PMD）**：
   - FindSecBugs 看到动态拼接 SQL 即报 `CWE-89`，未区分拼接片段是否为硬编码常量，导致原项目产生 17 条误报，进而在植入真实 SQL 注入（INJ-3）时引发**告警疲劳**（真实漏洞淹没在既有误报中）；
   - PMD 未分析局部变量是否逃逸到多线程，机械报 `UseConcurrentHashMap`。
3. **启发式安全规则过于保守（FindSecBugs）**：
   - 对含多组可选段的 URL 路由正则直接报 `REDOS`，未识别 `[^/]+` 与 `/` 字符集互斥、匹配时间严格线性 $O(n)$。
4. **需求契约与部署场景上下文缺失（LLM）**：
   - LLM 未结合测试套件与本地演示约束时，容易把刻意设计的幂等返回、虚构演示数据、本地 HTTP Cookie 配置按“通用生产红线”误判为漏洞。
5. **形式化建模范围与前置不变量依赖（Z3）**：
   - Z3 在严格前置约束下无误报，但需人工抽取建模规则；若遗漏前置不变量（欠约束过近似），才会生成业务不可达的伪反例。

## 3. 各工具在不同缺陷类型上的能力对比

| 缺陷类别 | SpotBugs + FindSecBugs | LLM 独立审计 | Z3 4.13.4 形式化验证 |
|---|---|---|---|
| 空指针 / 引用比较 (`CWE-476`, `CWE-597`) | **强**（全项目自动秒扫，字节码数据流准确） | **强**（且能推导完整 HTTP 触发路径） | **弱**（不在整数/不变量建模范围） |
| 资源关闭与异常处理 (`CWE-404`, `CWE-390`) | **强**（精准抓出 JDBC `PreparedStatement` 异常边泄漏与未关流） | **强**（抓出跨层异常覆盖与定时任务队头阻塞） | **弱**（不在建模范围） |
| 注入与 Web 安全 (`CWE-89`, `CWE-352`) | **中**（能抓污点汇，但动态 SQL 误报率高易告警疲劳） | **强**（能准确区分参数化拼接与真实注入） | **弱**（不适合 Web 污点流分析） |
| 数值溢出与数组/名额数学不变量 (`CWE-190`, `CWE-193`) | **弱**（漏报分页 32 位溢出与超卖差一错误） | **强**（能抓出业务语义超卖与溢出风险，但非穷举证明） | **极强**（给出可验证的精确数学反例，或全域 `unsat` 严格证明） |
| 数据库并发锁与架构级缺陷 (`CWE-833`, `CWE-400`) | **弱**（不懂 InnoDB 间隙锁与过滤器链顺序） | **极强**（唯一检出 InnoDB `REPEATABLE_READ` 间隙锁死锁与认证前过滤器饥饿） | **弱**（全栈数据库锁建模成本过高） |
| 自动化接入成本与确定性 | **极佳**（确定性输出、直接接入 Maven/CI） | **较弱**（耗时与 Token 成本高、需人工核验） | **中**（脚本本身完全确定可复现，但前期建模需人工编写） |

## 4. 同类 Java Web（Spring Boot + JDBC）项目工具组合建议

建议采用 **“静态工具做全量底盘 + 形式化求解器锁核心不变量 + LLM 做跨模块深度评审”** 的三层互补架构：
1. **每次提交（CI 门禁）**：`Checkstyle` + **规则裁剪后的 SpotBugs**（屏蔽 Spring DI `EI_EXPOSE_REP2`，保留 `CORRECTNESS` 与 `OBL` 资源泄漏检查），快速守住全项目底线。
2. **关键数值/状态不变量（核心算法层）**：对分页边界、名额扣减、数组下标、状态机转换等核心公式，使用 **Z3** 编写轻量约束验证脚本纳入回归，以零误报、数学完备的方式根除溢出与差一错误。
3. **版本发布前 / 关键 PR（架构与业务安全层）**：使用 **LLM 结合需求规格（`PROJECT.md`）与测试基线** 执行跨模块审计，专门补齐传统工具在数据库锁机制、并发竞态、权限一致性与深层业务逻辑上的盲区。
