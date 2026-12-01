import os, sys
import pytest
sys.path.insert(0, os.path.join(os.path.dirname(__file__), ".."))

MODEL_DIR = os.environ.get("MOV_MODEL_DIR", "/home/claude/work/onnx2")


@pytest.mark.skipif(not os.path.exists(f"{MODEL_DIR}/coreA_nb8.onnx"), reason="models not built")
def test_nb8_meets_gate():
    import eval_variants
    r = eval_variants.compare(MODEL_DIR, "fp32", "nb8", threads=2)
    assert r["agreement"] >= 0.97, r
    assert r["kl"] <= 0.001, r
