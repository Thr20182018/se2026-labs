# Z3 形式化验证说明（工具 3）

## 1. 工具选型与运行方式

本项目基于 Java 21 + Spring Boot 3.5 + MySQL JdbcTemplate，Java 字节码级模型检查工具（如 JBMC）不支持 Java 21 字节码与 Spring 容器框架。本实验采用 **Z3 4.13.4 SMT 求解器**（Python 3.12 本地隔离安装 `z3-solver==4.13.4.0`），编写源码表达式提取与约束翻译脚本 [verify_model.py](verify_model.py)，自动从 Java 源码中提取关键数值与不变量表达式，按 Java 有符号 32 位整数算术语义送入 Z3 求解。

复现命令（在仓库根目录执行，依赖仅装在项目局部被忽略目录 `lab4/target/python`）：

```powershell
python -m pip install --target lab4/target/python z3-solver==4.13.4.0
$env:PYTHONPATH = (Resolve-Path lab4/target/python).Path
python -X utf8 lab4/analyze/Z3/verify_model.py code lab4/analyze/Z3/raw/baseline.json
```

## 2. 验证的三条形式化性质

1. **分页总页数不变量（`QueryPage.java:13` 与 `ActivityQueryRepository.java:51`）**
   - 输入域：公开查询固定页大小 `pageSize = 8`，匹配总数 `total ∈ [0, 2^31 - 1]`。
   - 算术语义：Java `int` 加减按有符号 32 位补码回绕，整除向零截断。
   - 性质：当 `total == 0` 时 `pages == 1`；当 `total > 0` 时满足 `pages >= 1`、`pages * 8 >= total` 且 `(pages - 1) * 8 < total`。
2. **星期数组下标安全性（`SessionRow.java:40`）**
   - 输入域：`DayOfWeek.getValue()` 取值 `day ∈ [1, 7]`，从源码数组初始化器自动读取 `WEEKDAYS` 长度（8）。
   - 性质：下标 `0 <= index < 8`。
3. **场次名额满额防超卖不变量（`RegistrationService.java:74`）**
   - 输入域：`0 <= registered <= capacity <= 2^31 - 1`（无候补前置条件下），自动从源码解析 `boolean full = repository.registered(sessionId) <op> session.capacity()` 中的运算符。
   - 性质：若判定为未满（`!full`）并允许新报名 1 人，则报名后人数必须满足 `registered + 1 <= capacity`。

## 3. 验证结果（`sat` = 存在反例，`unsat` = 全域安全证明）

| 版本 | 分页上取整（`pagination`） | 星期数组下标（`weekdayBounds`） | 名额防超卖（`capacityOversell`） |
|---|---|---|---|
| **原项目**（[baseline.json](raw/baseline.json)） | **`sat`**：`total=2147483647, pages=-268435455`（`CWE-190` 真实溢出） | **`unsat`**（安全证明） | **`unsat`**（运算符 `>=`，安全证明） |
| **植入版 `exp/lab4-injected-bugs`**（[injected.json](raw/injected.json)） | **`sat`**：`total=2147483647, pages=-268435455` | **`unsat`** | **`sat`**（运算符 `>`）：`capacity=0, registered=0 -> afterRegister=1`（命中 INJ-5 `CWE-193`） |

## 4. 误报率与局限分析

- **误报数为 0（`false_positive.json` 为 `{}`）**：在严格按照 Java 32 位算术语义与业务前置不变量（如 `0 <= registered <= capacity`、`day ∈ [1, 7]`）建模后，求解器给出的每个 `sat` 反例都对应真实可构造的违例输入。
- **能力边界**：Z3 需要将 Java 逻辑抽象为数学约束，覆盖范围集中在数值算术、数组边界与状态不变量，无法直接替代静态/安全工具检测 SQL 注入（INJ-3）、文件流泄漏（INJ-2）或引用相等（INJ-4）；同时如果人工建模时遗漏前置不变量（欠约束抽象），则可能产生系统运行期不可达的伪反例。
