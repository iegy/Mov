#!/usr/bin/env bash
# usage: build_all.sh <voicetut_dir> <out_dir> <references.json>
# Builds embeddings, fp32 halves, real-input capture, then nb8 (8-bit weight-only, block 32) halves.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
V="$1"; O="$2"; R="$3"
python3 "$here/export_embeddings.py" "$V" "$O"
python3 "$here/export_halves.py" "$V" "$O"
python3 "$here/capture_real_inputs.py" "$V" "$O" "$R"
python3 "$here/build_nbits.py" 8 32 nb8 "$O"
python3 "$here/eval_variants.py" "$O" fp32 nb8
