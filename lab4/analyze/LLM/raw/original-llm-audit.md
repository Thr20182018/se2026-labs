# LLM 独立代码缺陷审计原始记录（原项目）

- **审计对象**：`code/src/main/java/edu/nju/workshop/` 全部 8 个包、SQL 脚本、`application.yml`、前端模板与脚本
- **审计方式**：独立只读上下文会话（未接触 SpotBugs / PMD 任何扫描结果），按 `lab4/analyze/LLM/prompt.md` 执行
- **审计时间**：2026-12-05

---

### LLM-01
- **CWE 编号**：CWE-833（Deadlock）
- **缺陷名称**：MySQL InnoDB `REPEATABLE_READ` 间隙锁死锁（Gap-Lock Deadlock in `ActivityManagementService`）
- **文件路径**：
  - `code/src/main/java/edu/nju/workshop/activity/ActivityManagementService.java`（第 25–31 行、第 92–103 行）
  - `code/src/main/java/edu/nju/workshop/activity/ActivityManagementRepository.java`（第 97–116 行）
  - `code/src/main/resources/db/V001__schema.sql`（第 49 行）
- **源码片段**：
```java
this.transaction = new TransactionTemplate(transactions); // 未设置 ISOLATION_READ_COMMITTED
```
```java
List<ManagedSession> sessions = jdbc.query(
    "SELECT * FROM sessions WHERE activity_id = ? ORDER BY id" + locking,
    (rs, row) -> session(rs), id);
```
- **影响分析（High）**：与 `RegistrationService`、`AttendanceService`、`ActivityLifecycleService` 显式设置 `ISOLATION_READ_COMMITTED` 不同，`ActivityManagementService` 默认使用 InnoDB `REPEATABLE_READ`。当两名组织者并发为两个不同的新建活动（尚无场次）调用 `addSession()` 时，`SELECT * FROM sessions WHERE activity_id = ? FOR UPDATE` 在 `idx_sessions_activity_status` 上获取共享兼容的 supremum 间隙锁，随后各自 `INSERT INTO sessions` 获取插入意向锁形成互等死锁（MySQL Error 1213）。

### LLM-02
- **CWE 编号**：CWE-400 / CWE-362（Uncontrolled Resource Consumption / Race Condition）
- **缺陷名称**：认证前在途请求过滤器可被未认证请求滥用（候补关闭饥饿与全局锁竞争）
- **文件路径**：
  - `code/src/main/java/edu/nju/workshop/registration/RegistrationRequestFilter.java`（第 19–48 行）
  - `code/src/main/java/edu/nju/workshop/registration/RegistrationAdmission.java`（第 13–41 行）
- **影响分析（High）**：`RegistrationRequestFilter` 使用 `@Order(Ordered.HIGHEST_PRECEDENCE)`，早于 Spring Security 认证/授权/CSRF 执行。未登录或无权限客户端可发起慢速 POST 占住在途凭据，阻止 `closeDueWaitlists()` 关闭过期候补；且 `RegistrationAdmission` 全局 `synchronized` 锁易受未认证随机 `sessionId` 洪泛争抢。

### LLM-03
- **CWE 编号**：CWE-755 / CWE-778（Improper Handling of Exceptional Conditions / Insufficient Logging）
- **缺陷名称**：定时批处理任务缺少单场次异常隔离导致队头阻塞（Head-of-Line Blocking）及候补关闭失败审计缺失
- **文件路径**：
  - `code/src/main/java/edu/nju/workshop/registration/RegistrationService.java`（第 244–264 行）
  - `code/src/main/java/edu/nju/workshop/attendance/AttendanceService.java`（第 94–127 行）
- **影响分析（High）**：`closeDueWaitlists()` 与 `markEndedAbsent()` 按 `ORDER BY s.id` 循环处理场次，单个场次抛出异常即中止整批循环，后续场次持续饥饿；且 `closeDueWaitlists()` 异常回滚时未写入 `EXPIRE_WAITLIST` 失败日志。

### LLM-04
- **CWE 编号**：CWE-476（NULL Pointer Dereference）
- **缺陷名称**：报名与容量接口多处未做空指针防御（`rawCapacity`、`RECEIPT` 请求属性、`RegistrationAdmission.end`）
- **文件路径**：
  - `code/src/main/java/edu/nju/workshop/registration/RegistrationService.java`（第 165–170 行）
  - `code/src/main/java/edu/nju/workshop/registration/RegistrationController.java`（第 35–40 行、第 51–57 行）
  - `code/src/main/java/edu/nju/workshop/activity/ActivityManagementController.java`（第 144–156 行）
  - `code/src/main/java/edu/nju/workshop/registration/RegistrationAdmission.java`（第 30–35 行）
- **影响分析（Medium）**：`RegistrationService.resize()` 直接 `rawCapacity.strip()` 未判空；`RegistrationController` 与 `ActivityManagementController` 直接解引用 `receipt.receivedAt()` 未判空；`RegistrationAdmission.end()` 在 `active.compute(...)` 回调内对可能为 `null` 的 `receipts` 直接调用 `.remove(...)`。

### LLM-05
- **CWE 编号**：CWE-862 / CWE-400（Missing Authorization Before Resource Locking）
- **缺陷名称**：签到接口在权限与归属校验之前即对任意 `sessionId` 加行级排他锁
- **文件路径**：`code/src/main/java/edu/nju/workshop/attendance/AttendanceService.java`（第 50–62 行）
- **影响分析（Medium）**：`checkIn()` 在校验 `actorId` 是否拥有 `activityId` 之前先对请求参数中的任意 `sessionId` 执行 `SELECT ... FOR UPDATE`，组织者可通过跨活动 ID 争抢他人热门场次的行锁。

### LLM-06
- **CWE 编号**：CWE-840（Business Logic Errors）
- **缺陷名称**：终态/已签到记录重复提交报名返回 HTTP 200 成功态，且绕过参数与截止校验、缺少失败审计
- **文件路径**：
  - `code/src/main/java/edu/nju/workshop/registration/RegistrationService.java`（第 61–73 行）
  - `code/src/main/java/edu/nju/workshop/registration/RegistrationRepository.java`（第 57–62 行）
- **影响分析（Medium）**：`repository.active()` 包含 `CHECKED_IN`、`ABSENT`、`WAITLIST_EXPIRED`，`apply()` 对上述状态均以 200 返回 `"已有申请：..."`，并跳过 `action` 与截止校验。（需结合项目需求与现有测试复核是否属于刻意设计或误报）

### LLM-07
- **CWE 编号**：CWE-840（Business Logic Errors）
- **缺陷名称**：允许创建/提交已过结束时间的历史场次导致“僵尸场次”，且签到未校验场次开始时间
- **文件路径**：
  - `code/src/main/java/edu/nju/workshop/activity/ActivityManagementService.java`（第 92–121 行、第 231–240 行）
  - `code/src/main/java/edu/nju/workshop/attendance/AttendanceService.java`（第 69–78 行）
- **影响分析（Medium）**：`validate(ManagedSession)` 仅检查 `deadline <= startTime < endTime`，允许保存 `endTime <= now` 的历史场次，保存后无法修改也无法取消；`checkIn()` 允许在场次开始前甚至报名截止前签到。

### LLM-08
- **CWE 编号**：CWE-755 / CWE-397（Improper Exception Handling）
- **缺陷名称**：失败审计写入异常吞没原始业务异常，且容量调整审计日志因果顺序颠倒
- **文件路径**：
  - `code/src/main/java/edu/nju/workshop/activity/ActivityManagementService.java`（第 262–272 行）
  - `code/src/main/java/edu/nju/workshop/registration/RegistrationService.java`（第 178–188 行）
  - `code/src/main/java/edu/nju/workshop/identity/AuditedAccessDeniedHandler.java`（第 61–89 行）
- **影响分析（Medium）**：`catch` 块中调用 `logs.failure(...)` 未做异常保护，若审计写入失败（如消息超 500 字符或连接波动）将覆盖原 4xx 业务异常；`RegistrationService.resize()` 先调用 `promote()` 写 `PROMOTE_WAITLIST` 再写 `UPDATE_CAPACITY`，导致倒序日志呈现“先递补、后增容”。

### LLM-09
- **CWE 编号**：CWE-400 / CWE-770（Uncontrolled Resource Consumption）
- **缺陷名称**：CSV 导出无界内存缓冲，核心查询 `DATE(s.start_time)` 索引失效及 `operation_logs` 缺业务索引
- **文件路径**：
  - `code/src/main/java/edu/nju/workshop/statistics/StatisticsService.java`（第 51–64 行）
  - `code/src/main/java/edu/nju/workshop/activity/ActivityQueryRepository.java`（第 30–36 行、第 91–98 行）
  - `code/src/main/resources/db/V001__schema.sql`（第 48、78–96 行）
- **影响分析（Medium）**：全量 CSV 加载到内存并三次拷贝；`DATE(s.start_time)` 包裹索引列导致 `idx_sessions_start` 失效。

### LLM-10
- **CWE 编号**：CWE-522 / CWE-316 / CWE-613（Credentials Retained in Session Memory）
- **缺陷名称**：`AccountUser` 未实现 `CredentialsContainer` 导致密码哈希常驻会话内存，且管理查询仅信任会话缓存角色
- **文件路径**：
  - `code/src/main/java/edu/nju/workshop/identity/AccountUser.java`（第 13–20 行、第 48–51 行）
  - `code/src/main/java/edu/nju/workshop/shared/ManagementScopeService.java`（第 22–24 行、第 54–58 行）
- **影响分析（Medium）**：认证后未擦除 `passwordHash`；管理查询未复查数据库最新角色。

### LLM-11
- **CWE 编号**：CWE-200 / CWE-209（Observable Response Discrepancy / ID Enumeration）
- **缺陷名称**：跨租户活动与场次编号存在性探测差异
- **文件路径**：
  - `code/src/main/java/edu/nju/workshop/shared/ManagementScopeService.java`（第 60–67 行）
  - `code/src/main/java/edu/nju/workshop/attendance/AttendanceService.java`（第 56–61 行）
  - `code/src/main/java/edu/nju/workshop/registration/RegistrationService.java`（第 49–60 行）
- **影响分析（Low）**：对象不存在与无权访问返回不同 HTTP 状态码或文案，可探测他人 ID 是否存在。

### LLM-12
- **CWE 编号**：CWE-614 / CWE-307 / CWE-798（Security Misconfiguration）
- **缺陷名称**：会话 Cookie 缺 `Secure` 属性、登录无防爆破限流、演示账号脚本位于主迁移目录
- **文件路径**：
  - `code/src/main/resources/application.yml`（第 16–21 行）
  - `code/src/main/java/edu/nju/workshop/config/SecurityConfig.java`（第 19–38 行）
  - `code/src/main/resources/db/V002__demo.sql`（第 1–18 行）
- **影响分析（Medium）**：演示/本地配置直接作为默认配置存在生产安全隐患。
