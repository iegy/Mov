"""Compare a quantized backbone variant against fp32 on captured real inputs."""
import sys
import numpy as np
import onnxruntime as ort

STEPS = (0, 6, 12, 20, 31)
MASK_ID = 1024


def _lsm(x):
    x = x.copy()
    x[..., MASK_ID] = -1e9
    x = x - x.max(-1, keepdims=True)
    return x - np.log(np.exp(x).sum(-1, keepdims=True))


def _load(model_dir, variant, threads):
    so = ort.SessionOptions()
    so.intra_op_num_threads = threads
    return [ort.InferenceSession(f"{model_dir}/core{h}_{variant}.onnx", so,
                                 providers=["CPUExecutionProvider"]) for h in "AB"]


def _logits(sessions, emb):
    a, b = sessions
    hidden = a.run(None, {"inputs_embeds": emb})[0]
    return b.run(None, {"hidden": hidden})[0]


def compare(model_dir, ref_variant, variant, threads=2):
    """Return {'agreement': top-1 agreement in [0,1], 'kl': mean KL(ref||variant)} on target positions."""
    d = np.load(f"{model_dir}/real_inputs.npz")
    tpos = d["tpos"]
    ref_s = _load(model_dir, ref_variant, threads)
    var_s = _load(model_dir, variant, threads)
    agree, kls = [], []
    for s in STEPS:
        e = d[f"emb{s}"]
        ref = _lsm(_logits(ref_s, e)[:, :, tpos])
        out = _lsm(_logits(var_s, e)[:, :, tpos])
        agree.append((ref.argmax(-1) == out.argmax(-1)).mean())
        kls.append((np.exp(ref) * (ref - out)).sum(-1).mean())
    return {"agreement": float(np.mean(agree)), "kl": float(np.mean(kls))}


if __name__ == "__main__":
    print(compare(sys.argv[1], sys.argv[2], sys.argv[3]))
