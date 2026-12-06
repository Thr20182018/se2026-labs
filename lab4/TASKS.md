# 实验四：任务拆解与进度看板

更新日期：2026-12-06。当前分支：`task/lab4-analysis-test-fix`。

| 序号 | 任务 | 状态 | 验收标准 |
|---|---|---|---|
| L4-1 | 建分支与实验四规范文档（`lab4/PLAN.md`、`lab4/TASKS.md`） | 已完成 | 目录约定、工具选型、JSON 格式与分支规则落盘 |
| L4-2 | 原项目软件分析：SpotBugs+FindSecBugs、LLM 独立盲审、Z3 形式化验证（+PMD 补充） | 已完成 | 三类核心工具（含 Z3 形式化验证）在原项目上运行并归档 |
| L4-3 | 独立分支 `exp/lab4-injected-bugs` 植入缺陷并完成三工具评估 JSON 与融合对比 | 已完成 | 植入 5 类典型缺陷；完成 `SpotBugs/`、`LLM/`、`Z3/`（+`PMD/`补充）的 TP/FP JSON、`injected-defects.md` 与 `comparison.md` |
| L4-4 | 接入 JaCoCo，编写子功能单元测试（覆盖率 ≥80% 且用例 ≥10 条）与 6 模块集成测试 | 已完成 | [截止受理单测](test/unit/README.md) 在 L4-5 后 14/14 通过，行 16/16、分支 6/6。[6 模块集成测试](test/integration/README.md) 在 MySQL 8.4.11 实跑 1/1 通过，报名到审计五个阶段均符合预期。生产与测试源码 Checkstyle 0 违规 |
| L4-5 | 定位并修复至少 3 个真实代码缺陷并补充回归测试 | 已完成 | `eb54dc0` 修复 5 项原版缺陷并新增 18 项回归。审查整改保留批处理原始异常、修正提交阶段审计归因，另增 6 项回归。本地 MySQL 全量 verify 191/191 通过，Checkstyle 0 违规，13307 已正常关闭。[修复与工具复验记录](fixes/README.md) |
| L4-6 | WSL2 运行 AFL++ 模糊测试，收集崩溃用例并复现 | 已完成 | 30 秒执行 176,173 次，保存 2 份输入。普通 GCC 构建对两份样本均因重叠时长为负触发 SIGABRT。[样本与复现日志](test/fuzz/README.md) |
| L4-7 | 新增 GitHub Actions 工作流并推送验证 | 已完成 | 初次推送通过 167 项。整改提交 `2aac3da` 的 Workshop CI 通过 191/191 项，Checkstyle 0 违规。[初次运行与截图](test/ci/README.md) · [整改与归档推送的 CI](fixes/README.md#github-actions-复验) |
| L4-8 | 同步进度文档并提交实验四 PR | 已完成 | 根目录进度和本看板随实验四 PR 提交，已验证本地报告的 Markdown 和 PDF 均由 Git 忽略。待学生审阅并合并 PR、审阅报告底稿，再将定稿的 `实验报告.pdf` 与 `project/`、`analyze/`、`test/` 核对并打包为 `实验4_学号_姓名.zip`。 |
