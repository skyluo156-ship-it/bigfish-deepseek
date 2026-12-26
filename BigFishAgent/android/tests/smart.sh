#!/bin/bash
set -euo pipefail
: "${JSON_JAR:?Set JSON_JAR}" "${HOST_LIB:?Path to compiled host libfish.so}"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
dir=$(cd "$(dirname "$0")/.." && pwd)
javac -Xlint:-options --release 8 -encoding UTF-8 -cp "$JSON_JAR" -d "$tmp" "$dir"/src/net/sky/fish/{Direct,Agent,Calculator,OfflineMath,ModelStore,LocalEngine,LocalFlow,PocketGlossary,ApprovalCheck,PlainEditor}.java "$dir"/tests/SmartTest.java
java -Djava.library.path="$(dirname "$HOST_LIB")" -cp "$JSON_JAR:$tmp" net.sky.fish.SmartTest "$1" "$dir/assets" "${2:-check}"
