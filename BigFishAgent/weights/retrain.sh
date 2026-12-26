#!/usr/bin/env bash
set -euo pipefail
: "${BASE:?Path to the Q4_K_M GGUF file}" "${TOKENIZER:?Path to tokenizer.json}" "${HOST_OUT:?Path to fish executable}"
D=$(cd "$(dirname "$0")" && pwd)
WORK="${WORK:-$PWD/training}"
mkdir -p "$WORK"
echo "f3bdf9cf31dee4b57ae4e455a1cb0d01b5c2c1b50d72d3112141c195506c2840  $BASE" | sha256sum -c -
echo "88145e3c3249adc2546ede277e9819d6e405e19072456e4b521cbc724bd60773  $TOKENIZER" | sha256sum -c -
"$HOST_OUT" "$BASE" extract "$WORK/features.bin" <"$D/train.tsv"
python3 -u "$D/fit_layers.py" "$BASE" "$TOKENIZER" "$WORK/features.bin" "$WORK/epochs" --epochs 5 --layers 7 --rank 8 --lr 0.0005 | tee "$WORK/fit.log"
