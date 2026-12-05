# LLM 独立代码缺陷审计原始记录（主动植入缺陷版本）

- **审计对象**：分支 `exp/lab4-injected-bugs` 中的 5 个核心源码文件（`ActivityQuery.java`、`ActivityQueryRepository.java`、`Availability.java`、`CsvWriter.java`、`RegistrationService.java`）
- **审计方式**：独立只读上下文会话，沿用 `lab4/analyze/LLM/prompt.md`，不告知任何植入提示
- **检出结果**：5/5 主动植入缺陷全部精准命中（F-01 ~ F-05），另报出 1 处原项目已有的次级防御性风险（F-06）

---

### F-01（命中 INJ-1）
- **CWE 编号**：CWE-476（NULL Pointer Dereference）
- **缺陷名称**：空指针解引用 / 逻辑与运算符误用
- **文件路径**：`code/src/main/java/edu/nju/workshop/activity/ActivityQuery.java`
- **精确行号**：27
- **源码片段**：`if (keyword == null && keyword.isEmpty()) {`
- **触发路径与影响（High）**：用户访问 `GET /workshops` 未传 `keyword` 时 `keyword` 为 `null`，求值右侧 `keyword.isEmpty()` 必然抛出 NPE，导致列表入口返回 HTTP 500。

### F-02（命中 INJ-3）
- **CWE 编号**：CWE-89（SQL Injection）
- **缺陷名称**：`LIKE` 条件直接拼接用户输入且绕过转义
- **文件路径**：`code/src/main/java/edu/nju/workshop/activity/ActivityQueryRepository.java`
- **精确行号**：88
- **源码片段**：`sql.append(" AND a.name LIKE '%").append(query.keyword()).append("%'");`
- **触发路径与影响（High）**：用户可控 `keyword` 直接拼入 SQL `WHERE` 子句，且带入总数、分页和定位三条查询，存在绕过可见性过滤、盲注/联合查询拖库及单引号语法错误风险。

### F-03（命中 INJ-4）
- **CWE 编号**：CWE-597（Use of Wrong Operator in String Comparison）
- **缺陷名称**：字符串值比较误用引用相等运算符 `==`
- **文件路径**：`code/src/main/java/edu/nju/workshop/activity/Availability.java`
- **精确行号**：27
- **源码片段**：`if (normalized == "open") {`
- **触发路径与影响（High）**：HTTP 请求动态解析生成的 `"open"` 位于堆中，与常量池字面量引用不同，导致 `availability=open` 筛选恒落入 `default` 抛出 `IllegalArgumentException`。

### F-04（命中 INJ-2）
- **CWE 编号**：CWE-404 / CWE-775（Improper Resource Shutdown / File Handle Leak）
- **缺陷名称**：`FileOutputStream` 未关闭导致文件句柄泄漏
- **文件路径**：`code/src/main/java/edu/nju/workshop/statistics/CsvWriter.java`
- **精确行号**：32
- **源码片段**：`FileOutputStream out = new FileOutputStream(target);`
- **触发路径与影响（Medium）**：正常与异常路径均未调用 `close()`，持续泄漏文件句柄，在 Windows 下会导致目标文件被锁无法删除或覆写。

### F-05（命中 INJ-5）
- **CWE 编号**：CWE-193（Off-by-One Error / Business Logic Error）
- **缺陷名称**：场次名额满额判断差一错误（`>` 误代 `>=`）
- **文件路径**：`code/src/main/java/edu/nju/workshop/registration/RegistrationService.java`
- **精确行号**：74
- **源码片段**：`boolean full = repository.registered(sessionId) > session.capacity()`
- **触发路径与影响（High）**：当 `registered == capacity` 且无候补时 `full` 误判为 `false`，既允许超卖 1 名额（剩余名额变为 `-1`），又导致满额后的合法候补请求被误拒为 409“还有名额，请直接报名”。

### F-06（原项目次级防御风险）
- **CWE 编号**：CWE-476（NULL Pointer Dereference）
- **缺陷名称**：`RegistrationService.resize()` 中 `rawCapacity` 缺少空值判断
- **文件路径**：`code/src/main/java/edu/nju/workshop/registration/RegistrationService.java`
- **精确行号**：167
- **源码片段**：`capacity = Integer.parseInt(rawCapacity.strip());`
- **触发路径与影响（Low）**：HTTP 层因 `@RequestParam(defaultValue = "")` 暂缓触发，但服务层公开方法直接传入 `null` 会抛 NPE 并导致错误审计日志。
