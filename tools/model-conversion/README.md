# Model conversion

Reproduces the on-device model files: two 14-layer ONNX halves (`coreA`, `coreB`), 8-bit weight-only
(`MatMulNBits`, block 32, audio heads kept fp32), plus embedding tables stored outside the graph.

    ./build_all.sh <voicetut_dir> <out_dir> <references.json>
    pytest tests            # quality gate: top-1 agreement >= 97%, KL <= 0.001 vs fp32 (MOV_MODEL_DIR overrides out_dir)

Needs `omnivoice`, `voicetut_tts`, `onnx`, `onnxruntime`, `torch` (CPU). Peak RAM is several GB; run on a machine with >= 16 GB.
