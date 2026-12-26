#!/bin/bash
set -euo pipefail
: "${LLAMA_SRC:?llama.cpp b8196}" "${HOST_BUILD:?host build}"
g++ -std=c++17 -O2 -pthread -fopenmp -I"$LLAMA_SRC/include" -I"$LLAMA_SRC/ggml/include" "$(dirname "$0")/fish.cpp" -o "${HOST_OUT:-fish}" -Wl,--start-group $(find "$HOST_BUILD" -name 'lib*.a') -Wl,--end-group -ldl -lm
