#!/bin/sh
# 用法：tools/retrace.sh <崩溃栈文件> [mapping.txt]
# 把 Release 的混淆栈还原成源码位置。mapping 默认取本地构建产物，缺失时可用 Release 附带的 mapping.txt。
set -eu

STACK="${1:-}"
if [ -z "$STACK" ] || [ ! -f "$STACK" ]; then
  echo "用法: tools/retrace.sh <crash-stack.txt> [mapping.txt]" >&2
  exit 2
fi

MAPPING="${2:-app/build/outputs/mapping/release/mapping.txt}"
# Release 资产是 mapping.txt.gz，这里自动解压到临时文件
case "$MAPPING" in
  *.gz)
    if [ ! -f "$MAPPING" ]; then
      echo "找不到 mapping：$MAPPING" >&2
      exit 2
    fi
    TMP_MAPPING="$(mktemp /tmp/eta-mapping.XXXXXX.txt)"
    gzip -dc "$MAPPING" > "$TMP_MAPPING"
    MAPPING="$TMP_MAPPING"
    ;;
esac
if [ ! -f "$MAPPING" ]; then
  echo "找不到 mapping：$MAPPING" >&2
  echo "从 Release 资产下载 mapping.txt 后作为第二个参数传入即可。" >&2
  exit 2
fi

R8_JAR="$(find "${HOME}/.gradle/caches/modules-2/files-2.1/com.android.tools/r8" -name 'r8-*.jar' 2>/dev/null | sort -V | tail -n 1 || true)"
if [ -z "$R8_JAR" ]; then
  echo "找不到 r8.jar：先跑一次 release 构建（会缓存 R8）或手动下载 R8。" >&2
  exit 2
fi

exec java -cp "$R8_JAR" com.android.tools.r8.retrace.Retrace "$MAPPING" "$STACK"
