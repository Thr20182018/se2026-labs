# 2.2.2 候补递补后的签到、统计与审计

本组测试验证同一名参与者从候补到签到的完整流程。组织者给满员场次增加一个名额后，原候补记录应获得名额，组织者可以对它签到，管理员随后能在统计名单和审计记录中查到同一笔业务。

[JUnit 集成测试源码](../../../code/src/test/java/edu/nju/workshop/WaitlistAttendanceJourneyTest.java)

## 测试对象与方法

采用自顶向下的场景测试，通过 MockMvc 发起表单登录、报名、增容、签到与管理查询请求。Spring Boot 加载实际安全过滤器、控制器、服务及 JdbcTemplate 仓储，业务写入由独立 MySQL 8.4 测试库承接。使用固定业务时钟，报名时场次未截止，签到时恰好开场。复用实验三的测试夹具创建一个容量为 1 的已发布场次和虚构账号。

| 阶段 | 模块与操作 | 预期输出 |
|---|---|---|
| 1 | identity、registration：两名参与者分别登录；林知远报名，陈安然主动候补 | 认证角色均为参与者；两条记录依次为 REGISTERED、WAITLIST，已占 1 个名额 |
| 2 | identity、activity、registration：所属组织者登录，把容量从 1 调为 2 | 提示递补 1 人；陈安然原记录变为 REGISTERED，已占 2 个名额 |
| 3 | attendance：组织者在开场时对递补记录签到 | 返回“签到成功”，原记录变为 CHECKED_IN |
| 4 | identity、statistics：管理员登录，按场次查询名单与汇总 | 名单 2 条；报名 2、到场 1、缺席 0、剩余 0；陈安然的实际签到时刻等于开场时间 |
| 5 | audit：管理员查询同一场次的操作日志 | 按新到旧依次是签到、增容、递补、加入候补、报名，五条均成功；递补由系统执行，候补、递补、签到关联同一记录 |

## 运行

Windows、JDK 21、Maven Wrapper 3.9.16、Spring Boot Test 3.5.16、JUnit 5、MySQL 8.4。测试基类通过 `TEST_DB_URL`、`TEST_DB_USERNAME`、`TEST_DB_PASSWORD` 连接专用库 `workshop_test`。运行前会在该库重建五张业务表并装入夹具。

在 `code/` 目录执行：

```powershell
.\mvnw.cmd -B "-Dtest=WaitlistAttendanceJourneyTest" test
```

当前测试源码已编译，Checkstyle 通过。集成实跑与各阶段实际输出待测试库运行授权。
