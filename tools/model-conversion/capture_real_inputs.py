import sys
import time, numpy as np, torch, onnxruntime as ort
torch.set_num_threads(2)
from omnivoice.models import omnivoice as ov
from voicetut_tts import VoiceTutTTS
D = sys.argv[2]
TEXT = "اتفقنا نعمل ال meeting بكرة الصبح، فياريت كل واحد يجهز ال presentation بتاعته."
so = ort.SessionOptions(); so.intra_op_num_threads = 2
tts = VoiceTutTTS.from_pretrained(sys.argv[1], device="cpu", dtype="float32", references=sys.argv[3])
A = ort.InferenceSession(f"{D}/coreA_fp32.onnx", so, providers=["CPUExecutionProvider"])
B = ort.InferenceSession(f"{D}/coreB_fp32.onnx", so, providers=["CPUExecutionProvider"])
CAP = {0, 6, 12, 20, 31}; state = {"call": 0, "tpos": None}; saved = {}
def fwd(self, input_ids, audio_mask, labels=None, attention_mask=None, document_ids=None, position_ids=None):
    emb = self._prepare_embed_inputs(input_ids, audio_mask).detach().numpy().astype(np.float32)
    twoB, L, _ = emb.shape; out = np.zeros((twoB, 8, L, 1025), np.float32)
    for r in range(twoB):
        n = int(attention_mask[r, 0, 0].sum()) if attention_mask is not None else L
        h = A.run(None, {"inputs_embeds": emb[r:r+1, :n]})[0]
        o = B.run(None, {"hidden": h})[0]; out[r:r+1, :, :n] = o
        if r == 0:   # conditional row of the single item
            if state["call"] == 0:
                state["tpos"] = np.where((audio_mask[0].numpy()) & (input_ids[0, 0].numpy() == 1024))[0]
            if state["call"] in CAP:
                saved[f"emb{state['call']}"] = emb[0:1, :n].copy(); saved[f"ref{state['call']}"] = o[:, :, :n].copy()
    state["call"] += 1
    return ov.OmniVoiceModelOutput(loss=None, logits=torch.from_numpy(out))
ov.OmniVoice.forward = fwd
torch.manual_seed(0)
t0 = time.time(); tts.synthesize(TEXT, speaker="Mohammed", num_step=32)
np.savez(D + "/real_inputs.npz", tpos=state["tpos"], **saved)
print("captured", sorted(saved.keys()), "tpos", len(state["tpos"]), f"{time.time()-t0:.0f}s")
