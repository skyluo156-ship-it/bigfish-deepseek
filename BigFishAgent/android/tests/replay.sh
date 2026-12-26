#!/usr/bin/env bash
set -eu
testdir="$(cd "$(dirname "$0")" && pwd)"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
: "${JSON_JAR:?Point JSON_JAR to android-json-0.0.20131108.vaadin1.jar}"
javac --release 8 -Xlint:-options -encoding UTF-8 -cp "$JSON_JAR" -d "$tmp" "$testdir"/../src/net/sky/fish/{Calculator,Agent,Client,Direct}.java "$testdir"/{AgentTest,Replay}.java
export REPLAY_CP="$JSON_JAR:$tmp"
python3 "$testdir/replay.py" "$@"
