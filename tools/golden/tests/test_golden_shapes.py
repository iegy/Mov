import json, os
import numpy as np
import pytest

G = os.environ.get("MOV_GOLDEN_DIR", os.path.join(os.path.dirname(__file__), "..", "..", "..", "golden"))


def rows(name):
    with open(os.path.join(G, name), encoding="utf-8") as f:
        return [json.loads(l) for l in f if l.strip()]


def test_normalization_rows():
    r = rows("normalization.jsonl")
    assert len(r) >= 300 and all(set(x) == {"in", "out"} for x in r)


def test_tokenizer_rows():
    r = rows("tokenizer.jsonl")
    assert len(r) >= 300 and all(set(x) == {"text", "ids"} and x["ids"] for x in r)


def test_duration_rows():
    r = rows("duration.jsonl")
    assert len(r) >= 50
    assert all(set(x) == {"text", "ref_text", "ref_tokens", "speed", "target_tokens"} for x in r)
    assert any(x["ref_text"] == "" for x in r)  # no-ref-text fallback case present


def test_preset_ref_tokens():
    z = np.load(os.path.join(G, "ref_tokens_presets.npz"))
    names = [k for k in z.files if not k.endswith("__rms")]
    assert len(names) == 19
    assert all(z[k].ndim == 2 and z[k].shape[0] == 8 for k in names)


def test_clip_ref_tokens():
    z = np.load(os.path.join(G, "ref_tokens_clips.npz"))
    names = [k for k in z.files if k.endswith("__tokens")]
    assert len(names) >= 10 and all(z[k].shape[0] == 8 for k in names)
    for k in names:
        base = k[:-len("__tokens")]
        assert os.path.exists(os.path.join(G, "ref_audio", base + ".wav"))
        assert f"{base}__preproc" in z.files and f"{base}__rms" in z.files


def test_generation_and_postprocess():
    g = np.load(os.path.join(G, "gen_tokens.npz"))
    assert g["tokens"].shape[0] == 8 and g["tokens"].shape[1] > 10
    p = np.load(os.path.join(G, "postprocess.npz"))
    assert p["wav"].dtype == np.float32 and p["wav"].ndim == 1 and p["wav"].size > 1000
