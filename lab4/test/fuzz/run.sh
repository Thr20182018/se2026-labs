#!/usr/bin/env bash
set -eu

cd -- "$(dirname -- "$0")"
work=$(mktemp -d /tmp/lab4-overlap.XXXXXX)
echo "AFL++ output: $work"
AFL_LLVM_INSTRUMENT=CLASSIC AFL_DONT_OPTIMIZE=1 \
    afl-clang-fast -std=c11 -Wall -Wextra -O0 -g overlap.c -o "$work/overlap-afl"

# WSL2 将 core 转发给外部处理器。本轮仅为子进程设置参数，样本另用 GCC 验证。
ulimit -c 0
if [[ $(cat /proc/sys/kernel/core_pattern) == '|'* ]]; then
    export AFL_I_DONT_CARE_ABOUT_MISSING_CRASHES=1
fi
AFL_NO_UI=1 afl-fuzz -V 30 -s 42 -i seeds -o "$work/out" -- "$work/overlap-afl" \
    > "$work/afl-output.txt" 2>&1
cat "$work/out/default/fuzzer_stats"
