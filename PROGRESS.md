# 项目进度

更新日期为 2026-12-06。实验三已合入 `main`。实验四 2.1–2.3 已完成，当前在 `task/lab4-analysis-test-fix` 做交付收尾。

## 实验三

T1–T7 完成活动发布、报名候补、取消递补、签到、名单统计与审计等流程。T7 验收覆盖 20 条需求，154 项测试通过，三类可靠性场景各通过 10/10 轮。1 万场次下的 100 次查询均正确且在 2 秒内完成，P95 为 1.44 秒。T7 和 Google Java Style 收尾分别经 PR #8、#9 合入主分支。[T7 验收记录](code/docs/T7验收记录.md) · [PR #8](https://github.com/Thr20182018/se2026-labs/pull/8) · [PR #9](https://github.com/Thr20182018/se2026-labs/pull/9)

## 实验四

| 环节 | 已验证的结果 |
|---|---|
| 2.1 软件分析 | 完成 SpotBugs + FindSecBugs、Gemini 独立盲审和 Z3 验证，保留 PMD 补充对照。5 类植入缺陷中，SpotBugs 明确新增检出 3 类，另 1 类与原告警重叠。Gemini 检出 5 类，Z3 检出模型覆盖的名额差一错误。[工具对照](lab4/analyze/injected-defects.md) |
| 2.2 软件测试与 CI | 截止受理 14/14 通过，目标类及凭据行覆盖 16/16、分支覆盖 6/6。六模块集成场景的五个阶段通过。AFL++ 保存 2 份区间样本，GCC 均复现断言失败。GitHub Actions 已接入 Java 21 与 MySQL 8.4 全量验证。[测试看板](lab4/TASKS.md) · [首次 CI 截图](lab4/test/ci/README.md) |
| 2.3 修复与审查 | 修复分页溢出、JDBC 异常路径泄漏、空值与凭据处理、跨活动首场插入的间隙锁冲突以及批处理失败隔离。审查整改保留原异常并修正提交阶段的审计归因。原有 167 项加上 18 项修复回归、6 项审查回归，本地和整改 CI 均通过 191/191，Checkstyle 0 违规。Z3 三项性质均为 unsat，SpotBugs 三条目标告警清零。[修复与复验](lab4/fixes/README.md) · [整改 CI](https://github.com/Thr20182018/se2026-labs/actions/runs/47635715967) |

## 下一步

由学生审阅实验四 PR 后合并，核填本地报告的学号、姓名并确认大模型使用记录。定稿后导出 PDF，按指导书 3.2 核对项目源码、分析和测试材料，再打包提交。
