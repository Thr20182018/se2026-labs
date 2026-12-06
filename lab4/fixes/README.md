# 2.3 原项目缺陷修复与复验

修前代码取自实验四任务分支的 `48cb165`。以下五项对应 2.1 的原版分析记录。[分析对照](../analyze/comparison.md)

2026-12-06 在 JDK 21、MySQL 8.4.11 下运行全量 Maven verify，**191 项全部通过**，失败、错误、跳过均为 0，Checkstyle 0 违规。测试集包含原有 167 项、五项缺陷修复新增的 18 项和审查整改新增的 6 项。测试完成后通过 mysqladmin 正常关闭 13307，核验该实例进程数与端口监听数均为 0。[本地验证记录](verify.txt)

| 缺陷与定位 | 修前根因 | 修改与回归断言 |
|---|---|---|
| 1 · Z3 · CWE-190 · `QueryPage.pages`、`ActivityQueryRepository.search` | 两处都先用 int 将总数加上页大小。当总数为 2,147,483,647、页大小为 8 时，修前模型得到负页数，查询也会错误地回到第一页。 | 两处共用 `QueryPage.pageCount`。空结果保留第一页，正总数先减一、整除后再加一。单测覆盖空结果、整页、余数、int 上界，以及页大小为 1 和 int 上界。仓储测试验证末页为 268,435,456，SQL 偏移为 2,147,483,640。[分页及仓储回归](../../code/src/test/java/edu/nju/workshop/activity/ActivityRepositoryTest.java) |
| 2 · SpotBugs · CWE-404 · `ActivityManagementRepository` 的活动与场次插入、`RegistrationRepository.insert` | 原先在创建语句的回调内绑定参数。绑定抛出异常时，JdbcTemplate 尚未收到语句，无法负责关闭它。 | 共用 `GeneratedKeyInsert`。创建回调立即交出语句，执行回调绑定参数、执行和读取主键，结果集由 try-with-resources 关闭。两个仓储分别通过实际 JdbcTemplate 调用模拟 JDBC 驱动，在第三个参数绑定时抛出 SQLException，断言原异常保留、语句恰好关闭一次。[活动测试](../../code/src/test/java/edu/nju/workshop/activity/ActivityRepositoryTest.java) · [报名测试](../../code/src/test/java/edu/nju/workshop/registration/RegistrationRepositoryTest.java) |
| 3 · SpotBugs / PMD（发布状态）、LLM（销号与容量）· CWE-476 · `RegistrationRepository.activityPublished`、`RegistrationAdmission.end`、`RegistrationService.resize` | 可空发布状态直接调用 equals，未知场次销号会访问空集合，缺少容量时会在校验前调用 strip。同一时刻的请求原先还会共享相同的销号依据。 | 常量比较将空状态判为未发布。销号仅移除本次登记的凭据，重复销号、未登记和空凭据均不影响其他请求。缺少容量走原有的 400 错误和失败审计，容量保持原值。[发布状态测试](../../code/src/test/java/edu/nju/workshop/registration/RegistrationRepositoryTest.java) · [凭据及覆盖率](../test/unit/README.md) · [容量测试](../../code/src/test/java/edu/nju/workshop/SessionWriteRegressionTest.java) |
| 4 · LLM · CWE-833 · `ActivityManagementService` 写事务 | 默认隔离级别下，InnoDB 的 REPEATABLE READ 可能对空的场次索引范围加间隙锁，不同活动的首场插入因此可能互相等待。 | 活动管理写事务显式使用 READ COMMITTED，继续按活动、场次顺序加行锁。两个组织者通过服务并发向各自的新活动添加首场，在各自的实际事务连接上核对隔离级别，并检查两个场次归属与两条成功审计。[MySQL 并发回归](../../code/src/test/java/edu/nju/workshop/SessionWriteRegressionTest.java) |
| 5 · LLM · CWE-755 / CWE-778 · `RegistrationService.closeDueWaitlists`、`AttendanceService.markEndedAbsent` | 单场次回滚会跳出循环，后面场次只能等下一轮。候补过期事务回滚后缺少失败审计。 | `SessionBatch` 逐场次执行并收集运行异常，在本轮结束后统一报告。候补过期沿用缺席转换的独立事务失败审计，记录系统身份和当时已知的活动、场次与报名号。两个任务各模拟第一场第二条成功审计失败，断言第一场全部回滚、失败审计独立提交、第二场同轮成功。重跑只处理第一场，成功审计没有重复。[批处理回归](../../code/src/test/java/edu/nju/workshop/SessionWriteRegressionTest.java) |

## 批处理审查整改

提交 `eb54dc0` 修复五项原版缺陷。本轮针对其中的候补过期和缺席转换补充了六项回归。

- **失败审计再次抛错（P2-1）**。批处理的单场次失败明细保留原始事务异常作为 cause，审计写入异常保存在该原始异常的 suppressed 列表中。两条任务分别验证异常对象、首场回滚及后续场次同轮提交。[服务回归测试](../../code/src/test/java/edu/nju/workshop/SessionWriteRegressionTest.java)
- **提交阶段归因（P3-2）**。逐条更新结束时清空当前报名号。两条任务分别在 Spring 的 `beforeCommit` 回调注入异常，验证独立失败审计保留活动号和场次号、报名号为空。原有逐条失败用例继续核对出错的具体报名号。
- **批处理汇总（P3-3）**。单场次失败的用例检查场次号和根因。独立单测另覆盖多个失败场次的编号、原始异常和顺序，以及全成功批次按输入顺序完成。[汇总回归测试](../../code/src/test/java/edu/nju/workshop/shared/SessionBatchTest.java)

在修前生产代码上运行这两个测试类，10 项中有 4 项失败，分别复现两个任务中的 P2-1 和 P3-2。整改后重新扫描，SpotBugs 的 108 条告警按类别和实例指纹逐项匹配 `eb54dc0` 的归档，Z3 的三项结果也与该提交一致。

## GitHub Actions 复验

整改提交 `2aac3da` 在 Java 21、MySQL 8.4 上通过 Workshop CI，191 项测试全部通过，失败、错误、跳过均为 0，Checkstyle 0 违规。[运行 47635715967](https://github.com/Thr20182018/se2026-labs/actions/runs/47635715967) · [作业日志](https://github.com/Thr20182018/se2026-labs/actions/runs/47635715967/job/146038281712)

本次证据归档提交另触发同一全量工作流。GitHub 的运行记录包含该次推送的提交 SHA、Run ID、网页链接和最终结论。[归档推送的 CI 记录](https://api.github.com/repos/Thr20182018/se2026-labs/actions/workflows/ci.yml/runs?event=push&branch=task%2Flab4-analysis-test-fix&created=2026-12-06T09%3A58%3A00Z..2026-12-06T10%3A03%3A00Z)

## 工具结果

| 检查 | 修前 | 修后 |
|---|---|---|
| Z3 4.13.4，公开查询固定每页 8 条，总数从 0 到 2,147,483,647 | 分页性质 sat | 分页、星期下标、名额不超卖三项均为 unsat。[修前输出](../analyze/Z3/raw/baseline.json) · [修后输出](z3.json) |
| SpotBugs 4.8.6 + FindSecBugs 1.13.0，Max / Low | 两个目标仓储各 1 条异常边资源泄漏，`activityPublished` 1 条空指针告警。全项目 111 条。 | 目标告警均为 0，全项目 108 条。扫描记录 0 个分析错误，列出 14 个未解析名称，详见 XML 的 Errors 节点。归档将机器上的仓库和 Maven 缓存路径替换为相对路径与占位符，保留全部 BugInstance。[修前 XML](../analyze/SpotBugs/raw/original-spotbugs.xml) · [修后 XML](spotbugs.xml) |
| JaCoCo 0.8.13，`RegistrationAdmission` 及内部凭据 | 12 个用例，行 14/14、分支 2/2 | 14 个用例，行 16/16、分支 6/6，均为 100%。[Surefire](../test/unit/surefire.txt) · [覆盖率 XML](../test/unit/jacoco.xml) |

Z3 脚本在识别到新的分页委托后，核对仓储使用同一函数，再从该函数读取算术表达式。原实现继续使用原有提取路径。两者共用原有的 Java int 回绕、向零整除和分页违例约束。[验证脚本](../analyze/Z3/verify_model.py)

## 复验命令

在仓库根目录使用实验四已有的 Z3 环境运行求解器。

```powershell
$env:PYTHONPATH = (Resolve-Path lab4/target/python).Path
python -X utf8 lab4/analyze/Z3/verify_model.py code lab4/fixes/z3.json
```

在 `code/` 下运行以下 Maven 命令。第一条生成单测覆盖率与静态分析报告。第二条需要测试进程的三个 `TEST_DB_*` 连接变量指向独立的 `workshop_test` 库，测试基类将在该库重建夹具。

```powershell
.\mvnw.cmd -B -o '-Plab4-unit-coverage,analysis' verify spotbugs:spotbugs
.\mvnw.cmd -B verify
```
