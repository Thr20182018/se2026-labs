# 2.2.4 GitHub Actions 持续集成

任务分支 `task/lab4-analysis-test-fix` 推送提交 `31605dc` 后，GitHub Actions 自动运行 Workshop CI。2026-12-06 运行成功，167 项测试全部通过，失败、错误和跳过均为 0，Checkstyle 0 违规。[运行 47628568731](https://github.com/Thr20182018/se2026-labs/actions/runs/47628568731)

## 工作流

[完整 ci.yml（含中文注释）](../../../.github/workflows/ci.yml)

| 配置 | 执行行为 |
|---|---|
| push、pull_request | 各分支推送及 PR 创建、更新时自动运行 |
| ubuntu-24.04、mysql:8.4 | 每次运行启动独立 runner 和 MySQL 服务容器，等待健康检查通过后执行测试。测试账号获授权访问本轮的 workshop_test 库 |
| actions/checkout、actions/setup-java | 检出触发版本，安装 Temurin JDK 21。按 code/pom.xml 缓存 Maven 依赖，两个 Action 的版本固定到提交 SHA |
| Maven Wrapper | 在 code/ 下执行默认的 verify 生命周期，运行 Surefire 的全部单元及集成测试，打包 JAR，再执行覆盖生产和测试源码的 Google Checkstyle |

## 运行证据

运行总时长 2 分 38 秒，其中 Maven verify 作业用时 2 分 33 秒。GitHub API 返回 9 个步骤全部成功，包括容器初始化、代码检出、JDK 设置、验证及收尾。[运行概览截图](actions-summary.png)显示工作流、push 事件、提交和成功状态。[步骤截图](actions-steps.png)显示同次任务的全部步骤。[作业日志](https://github.com/Thr20182018/se2026-labs/actions/runs/47628568731/job/146015571583)

以下摘自该作业的 Maven 输出。两项实验四测试均被默认测试集执行。

```text
Tests run: 1, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.541 s -- in edu.nju.workshop.WaitlistAttendanceJourneyTest
Tests run: 12, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.011 s -- in edu.nju.workshop.registration.RegistrationAdmissionTest
Tests run: 167, Failures: 0, Errors: 0, Skipped: 0
You have 0 Checkstyle violations.
BUILD SUCCESS
```

在仓库根目录可通过 GitHub CLI 复核该次记录。

```bash
gh run view 47628568731 --json event,headBranch,headSha,status,conclusion,jobs,url
gh run view 47628568731 --job 146015571583 --log
```
