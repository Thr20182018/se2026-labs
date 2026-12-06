# 2.2.2 候补递补后的签到、统计与审计

本组测试验证同一名参与者从候补到签到的完整流程。组织者给满员场次增加一个名额后，原候补记录应获得名额，组织者可以对它签到，管理员随后能在统计名单和审计记录中查到同一笔业务。

[JUnit 集成测试源码](../../../code/src/test/java/edu/nju/workshop/WaitlistAttendanceJourneyTest.java)

## 测试对象与方法

采用自顶向下的场景测试，通过 MockMvc 发起表单登录、报名、增容、签到与管理查询请求。Spring Boot 加载实际安全过滤器、控制器、服务及 JdbcTemplate 仓储，业务写入由独立 MySQL 8.4 测试库承接。使用固定业务时钟，报名时场次未截止，签到时恰好开场。复用实验三的测试夹具创建一个容量为 1 的已发布场次和虚构账号。

| 阶段与模块 | 操作 | 预期输出 | 实际输出 |
|---|---|---|---|
| 1 · identity、registration | 两名参与者登录，林知远报名，陈安然候补 | 首人获得唯一名额，第二人只进入队列 | 两人的参与者角色断言通过。首人状态为 REGISTERED，陈安然的 2 号记录为 WAITLIST，已占 1 个名额 |
| 2 · identity、activity、registration | 所属组织者登录，将容量从 1 调为 2 | 递补 1 人，原候补记录获得新增名额 | 返回“容量已更新，已递补 1 人。”，2 号记录变为 REGISTERED，已占 2 个名额 |
| 3 · attendance | 组织者在开场时为陈安然签到 | 签到成功，原记录转为已签到 | 返回“签到成功”，2 号记录变为 CHECKED_IN |
| 4 · identity、statistics | 管理员登录，按场次查询名单与汇总 | 名单 2 条，报名 2、到场 1、缺席 0、剩余 0，签到时间等于开场时间 | 名单 2 条，四项计数依次为 2、1、0、0。2 号记录属于陈安然，签到时刻为 2026-11-12 14:00 |
| 5 · audit | 管理员查询同一场次的日志 | 从新到旧依次是签到、增容、递补、加入候补、报名，递补由系统执行 | 五个操作顺序符合预期，结果全部为 SUCCESS。执行者依次为苏清和、苏清和、系统、陈安然、林知远。签到、递补、候补三条日志均关联 2 号记录 |

## 运行

2026-12-06 在 Windows、JDK 21、Maven Wrapper 3.9.16、Spring Boot Test 3.5.16、JUnit 5、MySQL 8.4.11 下执行。测试子进程通过 `TEST_DB_URL`、`TEST_DB_USERNAME`、`TEST_DB_PASSWORD` 连接本机 13307 端口的专用库 `workshop_test`。测试基类在该库重建五张业务表并装入夹具。

在 `code/` 目录执行：

```powershell
.\mvnw.cmd -B "-Dtest=WaitlistAttendanceJourneyTest" test
.\mvnw.cmd -B checkstyle:check
```

本次 Surefire 3.5.6 记录 1 项测试通过，失败、错误、跳过均为 0，用时 7.405 秒。五个阶段均在同一测试方法内执行。归档保留 Surefire 文本摘要以及同次 XML 报告 `testcase/system-out` 的五条输出。[运行证据](surefire.txt)

独立执行 Checkstyle 得到 `You have 0 Checkstyle violations.`。测试结束后已正常关闭临时实例，核对 13307 端口监听数和该实例的 MySQL 进程数均为 0。
