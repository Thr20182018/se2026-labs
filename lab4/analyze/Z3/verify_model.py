"""Translate selected Java expressions from campus-workshop to Z3 integer arithmetic."""
import argparse
import ast
import json
import re
from pathlib import Path

import z3


def signed32(value):
    return (value + 2**31) % 2**32 - 2**31


def expression(node, names):
    if isinstance(node, ast.Name):
        return names[node.id]
    if isinstance(node, ast.Constant) and type(node.value) is int:
        return z3.IntVal(node.value)
    if isinstance(node, ast.BinOp):
        a, b = expression(node.left, names), expression(node.right, names)
        if isinstance(node.op, ast.Add):
            return signed32(a + b)
        if isinstance(node.op, ast.Sub):
            return signed32(a - b)
        if isinstance(node.op, ast.Div) and z3.is_int_value(b) and b.as_long() > 0:
            # Java integer division truncates toward zero, including negative wrapped values.
            return z3.If(a >= 0, a / b, -((-a) / b))
    raise ValueError(f"unsupported Java arithmetic: {ast.dump(node)}")


def check(constraints, violation, variables):
    solver = z3.Solver()
    solver.add(*constraints, violation)
    result = solver.check()
    if result == z3.unknown:
        raise RuntimeError(solver.reason_unknown())
    record = {"status": str(result)}
    if result == z3.sat:
        model = solver.model()
        record["witness"] = {name: model.eval(term).as_long() for name, term in variables.items()}
    return record


def verify_pagination(activity_dir):
    source = (activity_dir / "QueryPage.java").read_text(encoding="utf-8")
    body = re.search(r"public int pages\(\)\s*\{(.*?)\n  \}", source, re.S)[1].strip()
    if body == "return pageCount(total, pageSize);":
        repository = (activity_dir / "ActivityQueryRepository.java").read_text(encoding="utf-8")
        if "Math.min(query.page(), QueryPage.pageCount(total, pageSize))" not in repository:
            raise ValueError("query no longer clamps to the modeled page count")
        body = re.search(r"static int pageCount\(int total, int pageSize\)\s*\{(.*?)\n  \}",
                         source, re.S)[1].strip()
    match = re.fullmatch(r"if \(total <= 0\)\s*\{\s*return 1;\s*\}\s*return (.*?);", body)
    if match is None:
        raise ValueError("unsupported pagination implementation")
    total = z3.Int("total")
    size = z3.IntVal(8)
    expr = expression(ast.parse(match[1], mode="eval").body,
                      {"total": total, "pageSize": size})
    pages = z3.If(total <= 0, 1, expr)
    invalid = z3.If(total == 0, pages != 1,
                    z3.Or(pages < 1, pages * size < total, (pages - 1) * size >= total))
    return check([total >= 0, total <= 2**31 - 1], invalid, {"total": total, "pages": pages})


def verify_weekday_bounds(activity_dir):
    row = (activity_dir / "SessionRow.java").read_text(encoding="utf-8")
    labels = re.findall(r'"(.*?)"', re.search(r"WEEKDAYS = \{(.*?)\};", row, re.S)[1])
    index_src = re.search(r"return WEEKDAYS\[(.*?)\];", row)[1]
    day = z3.Int("day")
    expr_src = index_src.replace("start.getDayOfWeek().getValue()", "day")
    index = expression(ast.parse(expr_src, mode="eval").body, {"day": day})
    return check([day >= 1, day <= 7], z3.Or(index < 0, index >= len(labels)),
                 {"day": day, "index": index})


def verify_capacity_invariant(registration_dir):
    source = (registration_dir / "RegistrationService.java").read_text(encoding="utf-8")
    match = re.search(
        r"boolean full = repository\.registered\(sessionId\)\s*(>=|>|<=|<|==)\s*session\.capacity\(\)",
        source)
    if match is None:
        raise ValueError("unsupported full-capacity expression in RegistrationService.java")
    op = match[1]
    registered, capacity = z3.Ints("registered capacity")
    if op == ">=":
        full = registered >= capacity
    elif op == ">":
        full = registered > capacity
    elif op == "<=":
        full = registered <= capacity
    elif op == "<":
        full = registered < capacity
    else:
        full = registered == capacity

    # Under valid pre-state (0 <= registered <= capacity, capacity in signed 32-bit int),
    # if full is False then admitting one more participant must not exceed capacity.
    admitted = z3.Not(full)
    oversell = z3.And(admitted, registered + 1 > capacity)
    res = check(
        [capacity >= 0, capacity <= 2**31 - 1, registered >= 0, registered <= capacity],
        oversell,
        {"capacity": capacity, "registered": registered, "afterRegister": registered + 1},
    )
    res["operator"] = op
    return res


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("code", type=Path, help="path to code/ directory")
    parser.add_argument("output", type=Path, help="output json file")
    args = parser.parse_args()
    base = args.code / "src/main/java/edu/nju/workshop"
    report = {
        "z3": z3.get_version_string(),
        "pageSize": 8,
        "pagination": verify_pagination(base / "activity"),
        "weekdayBounds": verify_weekday_bounds(base / "activity"),
        "capacityOversell": verify_capacity_invariant(base / "registration"),
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()
