#!/bin/bash
set -eu
: "${LLAMA_SRC:?llama.cpp b8196}" "${HOST_BUILD:?host build}" "${JAVA_HOME:?Java development kit}"
g++ -std=c++17 -O2 -fPIC -shared -DFISH_JNI -pthread -fopenmp -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" -I"$LLAMA_SRC/include" -I"$LLAMA_SRC/ggml/include" "$(dirname "$0")/fish.cpp" -o "${HOST_LIB:-libfish.so}" -Wl,--start-group $(find "$HOST_BUILD" -name 'lib*.a') -Wl,--end-group -ldl -lm
