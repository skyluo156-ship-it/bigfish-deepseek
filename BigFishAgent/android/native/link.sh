#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_NDK_HOME:?NDK r27c}" "${LLAMA_SRC:?llama.cpp b8196}" "${BUILD_DIR:?llama.cpp Android build}"
T="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
OUT=../jni/lib/arm64-v8a
mkdir -p "$OUT"
"$T/aarch64-linux-android26-clang++" -march=armv8-a -std=c++17 -fPIC -O2 -DFISH_JNI -shared -static-libstdc++ -I"$LLAMA_SRC/include" -I"$LLAMA_SRC/ggml/include" fish.cpp \
  -Wl,-z,max-page-size=16384 -Wl,--start-group "$BUILD_DIR"/src/libllama.a "$BUILD_DIR"/ggml/src/libggml*.a -Wl,--end-group \
  -Wl,--gc-sections -Wl,--exclude-libs,ALL -Wl,--no-undefined -Wl,-soname,libfish.so -s -llog -landroid -ldl -lm -o "$OUT/libfish.so"
"$T/llvm-readelf" -l -d "$OUT/libfish.so" | grep -E 'LOAD|NEEDED'
