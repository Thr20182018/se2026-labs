# 2.2.1 报名截止受理的单元测试

REQ-011 按服务器接收时间判断报名截止资格。截止任务准备关闭某场次的候补队列时，需要知道这个场次是否还有截止前收到的请求。本组测试验证 `RegistrationAdmission` 的登记、查找和完成操作。

[JUnit 测试源码](../../../code/src/test/java/edu/nju/workshop/registration/RegistrationAdmissionTest.java) · [被测类](../../../code/src/main/java/edu/nju/workshop/registration/RegistrationAdmission.java)

## 测试方法与结果

2026-12-06 在 Windows、JDK 21、Maven Wrapper 3.9.16 下使用 JUnit 5 和 JaCoCo 0.8.13 执行。每个用例单独构造被测对象，直接注入可控时钟；运行无需 Spring 容器或数据库。以下用 D 表示报名截止时刻，ns 表示纳秒。

| 用例 | 输入或操作 | 预期输出 | 实际输出 |
|---|---|---|---|
| U01 | 查询从未登记过的场次 | 无待处理请求 | false |
| U02 | 接收时间 D − 1 ns | 截止任务应等候 | true |
| U03 | 接收时间恰好为 D | 截止任务可继续 | false |
| U04 | 接收时间 D + 1 ns | 截止任务可继续 | false |
| U05 | 场次 17 在 D − 123 ns 登记 | 凭据保留场次号与精确接收时刻 | 17、D − 123 ns |
| U06 | 截止前登记，时钟推进至 D + 60 秒 | 未完成的请求仍计入 | true |
| U07 | 完成场次中唯一的请求 | 解除等待 | false |
| U08 | 两次不同时间到达，后到者先完成 | 先保持等待，两者均完成后解除 | true → false |
| U09 | 截止前和恰好截止各有一个请求，完成前者 | 留下的请求不阻止关闭 | false |
| U10 | 两个请求在同一纳秒到达，依次完成 | 完成一个后仍等待，两个都完成后解除 | true → false |
| U11 | 两个场次在同一时刻登记，只完成场次 1 | 两个场次独立计数 | 场次 1 为 false，场次 2 为 true |
| U12 | 一个场次清空后在 D − 1 ns 再次登记 | 新凭据记录新的到达时间，重新进入等待 | D − 1 ns、true |
| U13 | 两个请求在同一纳秒到达，各自重复销号 | 重复销号只影响原请求，最后一个结束后解除等待 | true → false |
| U14 | 传入空凭据、未知场次凭据，以及场次号和时刻都相同的未登记凭据 | 均保留原请求，直至其实际凭据销号 | true → false |

修复后 Surefire 记录 **14 项通过，失败、错误、跳过均为 0**。U02–U04 是同一参数化测试的三次独立执行，U13–U14 验证本轮销号修复。[运行摘要](surefire.txt)

| JaCoCo 指标 | 覆盖 / 总数 | 覆盖率 |
|---|---:|---:|
| 可执行行 | 16 / 16 | 100% |
| 字节码分支 | 6 / 6 | 100% |
| 字节码指令 | 93 / 93 | 100% |

统计范围为 `RegistrationAdmission` 及其内部凭据 `Receipt`。主类占 15 行、6 个分支，凭据占 1 行。分支覆盖空凭据判断、凭据身份匹配和场次清空。U02–U04 另行验证截止时刻的边界。[JaCoCo 原始 XML](jacoco.xml)

## 复现

在 `code/` 下执行：

```powershell
.\mvnw.cmd -B -Plab4-unit-coverage verify
```

该 Maven profile 单独运行本组测试，覆盖率数据每次重新采集。打开 `target/site/jacoco/index.html` 可逐行查看结果，目录中的 `jacoco.xml` 是同一次运行的机器可读报告。Surefire 摘要位于 `target/surefire-reports/edu.nju.workshop.registration.RegistrationAdmissionTest.txt`。
