#!/usr/bin/env bash
set -euo pipefail
: "${LLAMA_SRC:?Set the path to llama.cpp b8196}" "${HOST_BUILD:?Path for Linux build}" "${JAVA_HOME:?Java development kit}"
cmake -S "$LLAMA_SRC" -B "$HOST_BUILD" -G Ninja -DCMAKE_BUILD_TYPE=Release -DCMAKE_POSITION_INDEPENDENT_CODE=ON -DGGML_NATIVE=ON -DGGML_CCACHE=OFF -DLLAMA_CURL=OFF -DLLAMA_BUILD_TESTS=OFF -DLLAMA_BUILD_EXAMPLES=OFF -DLLAMA_BUILD_TOOLS=OFF -DBUILD_SHARED_LIBS=OFF -DGGML_OPENMP=ON -DCMAKE_CXX_FLAGS_RELEASE="-O2 -DNDEBUG" -DCMAKE_C_FLAGS_RELEASE="-O2 -DNDEBUG"
cmake --build "$HOST_BUILD" --target llama -j "${JOBS:-4}"
bash "$(dirname "$0")/host.sh"
bash "$(dirname "$0")/host-jni.sh"
