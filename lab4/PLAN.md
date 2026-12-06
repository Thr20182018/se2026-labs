# 实验四：软件分析、测试与修复 — 实施规范与计划

创建日期：2026-12-05。对应任务书：`实验四：软件分析、测试与修复.pdf`（截止时间：2026-12-19 00:10）。

## 1. 目标与范围

围绕实验三完成的「校园工作坊报名与候补管理系统」（`code/`，Java 21 + Spring Boot 3.5.16 + MySQL 8.4）完成：
1. **软件分析（2.1）**：使用三类工具对原项目与主动植入缺陷版本进行扫描与能力对比，输出各工具的 `true_positive.json` 与 `false_positive.json`。
2. **软件测试（2.2）**：补充子功能单元测试与覆盖率报告（>= 80% 且 >= 10 条）、1 组覆盖全部 6 个业务模块的集成测试、AFL++ 模糊测试并复现崩溃、GitHub Actions 持续集成配置与全绿运行证据。
3. **缺陷修复（2.3）**：结合分析与测试结果，定位并修复至少 3 个真实代码缺陷并补充回归测试，确保全量验证通过。

## 2. 已确认工具选型

| 部分 | 工具 / 路线 | 说明 |
|---|---|---|
| 静态分析工具 1 | **SpotBugs + FindSecBugs** | 通过 Maven 插件扫描编译后字节码，覆盖空指针、资源泄漏、安全隐患等 |
| 大语言模型工具 2 | **LLM 独立盲审（Gemini）** | 设计针对 Spring Boot + JdbcTemplate + 并发/权限/导出的 Prompt，在独立只读上下文下审计全部 8 个模块与植入版本 |
| 形式化工具 3 | **Z3 4.13.4 SMT 求解器** | 因 JBMC 不支持 Java 21 + Spring 字节码，采用 Z3 对分页 32 位算术、星期数组下标与名额防超卖不变量做形式化建模与数学反例求解（同时保留 **PMD 7.7.0** 作为补充静态分析对照） |
| 单元测试与覆盖率 | **JUnit 5 + JaCoCo** | 针对核心子功能编写独立单元测试并输出行覆盖率与分支覆盖率 |
| 集成测试 | **JUnit 5 + Spring Boot Test + MySQL 8.4** | 1 组 6 模块集成测试（`identity`、`activity`、`registration`、`attendance`、`statistics`、`audit`） |
| 模糊测试 | **WSL2 (`Ubuntu-22.04-D`) + AFL++** | 按指导书推荐在 C 语言小型目标上执行覆盖率引导模糊测试并复现崩溃 |
| 持续集成 (CI) | **GitHub Actions** | `.github/workflows/ci.yml` + `mysql:8.4` service container，自动执行 `./mvnw verify` |

## 3. 目录约定与分支规则

```text
lab4/
├── PLAN.md                  # 本文件：实验四规范与工具选型
├── TASKS.md                 # 任务拆解与进度看板
├── analyze/                 # 对应提交包中的 analyze/（核心三目录：SpotBugs、LLM、Z3）
│   ├── SpotBugs/
│   │   ├── true_positive.json
│   │   ├── false_positive.json
│   │   └── raw/             # 原始扫描输出与植入实验原始输出
│   ├── LLM/
│   │   ├── true_positive.json
│   │   ├── false_positive.json
│   │   ├── prompt.md        # 完整 Prompt 设计
│   │   └── raw/             # 原始审计记录
│   ├── Z3/
│   │   ├── true_positive.json
│   │   ├── false_positive.json
│   │   ├── verify_model.py  # Z3 形式化建模与求解脚本
│   │   ├── review.md        # 形式化性质与反例说明
│   │   └── raw/             # baseline.json 与 injected.json
│   ├── PMD/                 # 补充静态分析对照记录（不占三工具名额，供扩展参考）
│   ├── injected-defects.md  # 主动植入缺陷清单与各工具检出对比表
│   └── comparison.md        # 工具能力对比与误报原因分析素材
├── test/                    # 对应提交包中的 test/
│   ├── unit/                # 单元测试说明与 JaCoCo 覆盖率摘录
│   ├── integration/         # 6 模块集成测试说明与执行记录
│   ├── fuzz/                # AFL++ 模糊测试目标、脚本、崩溃用例与复现日志
│   └── ci/                  # CI 配置说明与 GitHub Actions 截图路径记录
└── fixes/                   # 缺陷定位、修复说明与回归验证记录
```

分支规则：
- `task/lab4-analysis-test-fix`：正式开发分支，包含 `lab4/` 记录、JaCoCo 配置、新增单元测试与集成测试、真实缺陷修复和 CI 配置；验收后提 PR 合入 `main`。
- `exp/lab4-injected-bugs`：基于 `main` 创建的临时实验分支，仅用于 2.1 主动植入缺陷并跑三类工具采集数据，**绝不合入 `main`**。

## 4. JSON 记录格式约定

`true_positive.json` 与 `false_positive.json` 严格沿用指导书示例格式，每工具检查最多 5 条不同类型报告，键名为 `"1"`、`"2"`...，字段包含：
- `CWE`：对应 CWE 编号（无对应 CWE 的代码规范/设计缺陷标 `"N/A"` 并在 `name` 中写明规则名）
- `name`：缺陷/规则名称
- `File`：相对项目路径（如 `code/src/main/java/...`）
- `Line`：行号字符串
- `At`：对应源码片段
- `source`（补充字段，便于区分）：`"original"`（原项目）或 `"injected"`（主动植入）
- `reason`（补充字段，便于核对与写报告）：简明判定依据

## 5. 约束与红线

- 生产代码与测试代码改动必须保持 Checkstyle Google Java Style 0 违规（`.\mvnw.cmd checkstyle:check`）。
- 凭据、数据库密码不进入代码、JSON、日志与提交。
- 涉及 CI/CD 配置修改（`.github/workflows/ci.yml`）、在 WSL2 安装 `afl++` 系统依赖、以及 `git push` 时，须先取得用户明确许可再执行。
