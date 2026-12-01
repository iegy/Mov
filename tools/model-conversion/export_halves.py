import sys
import torch, torch.nn as nn, os, numpy as np, gc
torch.set_num_threads(2)
from omnivoice.models.omnivoice import OmniVoice
OUT = sys.argv[2]
model = OmniVoice.from_pretrained(sys.argv[1], device_map="cpu", dtype=torch.float32).eval()
for name in ("audio_tokenizer","asr_model","asr_pipe"):
    if hasattr(model, name): setattr(model, name, None)
model.llm.embed_tokens.weight = nn.Parameter(torch.zeros(1, 1024)); model.audio_embeddings.weight = nn.Parameter(torch.zeros(1, 1024)); gc.collect()
llm = model.llm; layers = list(llm.layers); N = len(layers); K = N // 2
print("layers:", N, "split at", K, "| llm type:", type(llm).__name__, flush=True)
orig_norm = llm.norm


def setup(lo, hi, norm):
    llm.layers = nn.ModuleList(layers[lo:hi]); llm.norm = norm

class Half(nn.Module):
    def __init__(s, heads):
        super().__init__(); s.m = model; s.heads = heads
    def forward(s, x):
        B, S, _ = x.shape
        mask = torch.ones(B, 1, S, S, dtype=torch.bool)
        h = llm(inputs_embeds=x, attention_mask=mask, return_dict=True)[0]
        if not s.heads: return h
        return model.audio_heads(h).view(B, S, 8, 1025).permute(0, 2, 1, 3)

x = torch.from_numpy(np.load(f"{OUT}/check_in.npy")); full = np.load(f"{OUT}/check_out.npy")
setup(0, K, nn.Identity()); A = Half(False).eval()
setup(K, N, orig_norm); Bm = Half(True).eval()
with torch.no_grad():
    setup(0, K, nn.Identity()); a = A(x)
    setup(K, N, orig_norm); b = Bm(a)
print("halves vs full max diff:", float(np.abs(b.numpy() - full).max()), flush=True)
for nm, lo, hi, norm, heads, inn, arg in (("coreA", 0, K, nn.Identity(), False, "inputs_embeds", x), ("coreB", K, N, orig_norm, True, "hidden", a.detach())):
    setup(lo, hi, norm); mod = Half(heads).eval()
    outax = 2 if heads else 1
    torch.onnx.export(mod, (arg,), f"{OUT}/{nm}_fp32.onnx", input_names=[inn], output_names=["out"],
        dynamic_axes={inn: {0: "b", 1: "s"}, "out": {0: "b", outax: "s"}}, opset_version=17, dynamo=False)
    print(nm, "exported", round(os.path.getsize(f"{OUT}/{nm}_fp32.onnx")/1e6), "MB", flush=True)
