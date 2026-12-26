#!/bin/bash
set -euo pipefail
: "${JSON_JAR:?Set JSON_JAR}" "${HOST_LIB:?Path to compiled host libfish.so}"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
dir=$(cd "$(dirname "$0")/.." && pwd)
javac --release 8 -encoding UTF-8 -cp "$JSON_JAR" -d "$tmp" "$dir"/src/net/sky/fish/{Direct,Agent,Calculator,OfflineMath,ModelStore,LocalEngine}.java "$dir"/tests/LocalTest.java
java -Djava.library.path="$(dirname "$HOST_LIB")" -cp "$JSON_JAR:$tmp" net.sky.fish.LocalTest "$1" "$2" "$tmp" "$3" "${4:-both}"
