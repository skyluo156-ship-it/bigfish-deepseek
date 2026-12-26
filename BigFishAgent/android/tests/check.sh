#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/.."
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
: "${JSON_JAR:?Point JSON_JAR to android-json-0.0.20131108.vaadin1.jar}"
javac --release 8 -Xlint:-options -encoding UTF-8 -cp "$JSON_JAR" -d "$tmp" src/net/sky/fish/{Calculator,Agent,Client,Direct}.java tests/AgentTest.java
java -cp "$JSON_JAR:$tmp" net.sky.fish.AgentTest assets/voice.json
