"""Generate golden parity data by running the reference Python packages.
usage: gen_golden.py <voicetut_dir> <references.json> <out_dir> [stages...]
stages: text presets clips gen   (default: all)"""
import json, os, sys
import numpy as np, soundfile as sf, torch
torch.set_num_threads(2)
from omnivoice.models import omnivoice as ov
from omnivoice.utils.audio import load_audio, remove_silence, trim_long_audio
from voicetut_tts import VoiceTutTTS

SR = 24000
HERE = os.path.dirname(os.path.abspath(__file__))
V, REFS, OUT = sys.argv[1], sys.argv[2], sys.argv[3]
STAGES = sys.argv[4:] or ["text", "presets", "clips", "gen"]
os.makedirs(f"{OUT}/ref_audio", exist_ok=True)
tts = VoiceTutTTS.from_pretrained(V, device="cpu", dtype="float32", references=REFS)
model = tts.model
speakers = tts.list_speakers()
sentences = [l.rstrip("\n") for l in open(f"{HERE}/sentences_ar_en.txt", encoding="utf-8") if l.strip()]


def dump(name, rows):
    with open(f"{OUT}/{name}", "w", encoding="utf-8") as f:
        for r in rows:
            f.write(json.dumps(r, ensure_ascii=False) + "\n")


def preset_prompt(sp):
    return model.create_voice_clone_prompt(sp.audio_path, sp.reference_text)


if "text" in STAGES:
    norm = [{"in": s, "out": tts.normalizer.normalize(s)} for s in sentences]
    dump("normalization.jsonl", norm)
    tok = model.text_tokenizer
    rows = []
    for r in norm:
        wrapped = f"<|text_start|>{r['out']}<|text_end|>"
        ids = ov._tokenize_with_nonverbal_tags(wrapped, tok)[0].tolist()
        rows.append({"text": wrapped, "ids": ids})
    dump("tokenizer.jsonl", rows)
    # style prefix strings too (one fixed set)
    style = ["<|denoise|><|lang_start|>None<|lang_end|><|instruct_start|>None<|instruct_end|>",
             "<|lang_start|>None<|lang_end|><|instruct_start|>None<|instruct_end|>"]
    dump("tokenizer_style.jsonl", [{"text": t, "ids": tok(t).input_ids} for t in style])
    drows = []
    for sp in speakers[:6]:
        p = preset_prompt(sp)
        for s in norm[::6][:12]:
            for speed in (1.0, 0.8, 1.2):
                est = model._estimate_target_tokens(s["out"], p.ref_text, p.ref_audio_tokens.size(-1), speed)
                drows.append({"text": s["out"], "ref_text": p.ref_text, "ref_tokens": int(p.ref_audio_tokens.size(-1)),
                              "speed": speed, "target_tokens": est})
    for s in norm[:20]:  # no reference text -> fallback heuristic
        drows.append({"text": s["out"], "ref_text": "", "ref_tokens": 0, "speed": 1.0,
                      "target_tokens": model._estimate_target_tokens(s["out"], "", 0, 1.0)})
    dump("duration.jsonl", drows)

if "presets" in STAGES:
    arrs = {}
    for sp in speakers:
        p = preset_prompt(sp)
        arrs[sp.speaker_id] = p.ref_audio_tokens.cpu().numpy().astype(np.int16)
        arrs[sp.speaker_id + "__rms"] = np.float32(p.ref_rms)
    np.savez(f"{OUT}/ref_tokens_presets.npz", **arrs)
    json.dump({sp.speaker_id: preset_prompt(sp).ref_text for sp in speakers},
              open(f"{OUT}/ref_texts_presets.json", "w", encoding="utf-8"), ensure_ascii=False, indent=1)

if "clips" in STAGES:
    def src(i):
        sp = speakers[i % len(speakers)]
        return load_audio(sp.audio_path, SR).reshape(-1), sp.reference_text
    clips = {}  # name -> (samples, sr, ref_text)
    w, t = src(0); clips["plain"] = (w, SR, t)
    w, t = src(1); clips["quiet"] = (w * 0.02, SR, t)
    w, t = src(2); h = len(w) // 2; clips["mid_silence"] = (np.concatenate([w[:h], np.zeros(2 * SR, np.float32), w[h:]]), SR, t)
    w, t = src(3); clips["lead_trail_silence"] = (np.concatenate([np.zeros(SR, np.float32), w, np.zeros(2 * SR, np.float32)]), SR, t)
    w, t = src(4); clips["stereo"] = (np.stack([w, w * 0.9], 1), SR, t)
    w, t = src(5); import torchaudio
    for rate in (44100, 48000, 16000):
        r = torchaudio.functional.resample(torch.from_numpy(w[None]), SR, rate).numpy()[0]
        clips[f"sr{rate}"] = (r, rate, t)
    ws, ts = zip(*[src(i) for i in (6, 7, 8)])
    clips["over20s"] = (np.concatenate(ws), SR, " ".join(ts))
    w, t = src(9); clips["short"] = (w[: int(1.5 * SR)], SR, "نعم")
    rng = np.random.default_rng(0)
    w, t = src(10); clips["noisy"] = ((w + rng.normal(0, 0.01, w.shape)).astype(np.float32), SR, t)
    arrs = {}
    for name, (w, sr, text) in clips.items():
        path = f"{OUT}/ref_audio/{name}.wav"
        sf.write(path, w, sr, subtype="PCM_16")
        print('clip', name, round(len(w)/sr,1), 's', flush=True)
        rms0 = float(np.sqrt(np.mean(load_audio(path, SR) ** 2)))
        arrs[f"{name}__rms"] = np.float32(rms0)
        if len(w) / sr <= 15:  # encoding >15 s OOMs the 8 GB sandbox (torch fp32 codec); preproc is still recorded
            p = model.create_voice_clone_prompt(path, text)
            arrs[f"{name}__tokens"] = p.ref_audio_tokens.cpu().numpy().astype(np.int16)
            arrs[f"{name}__text"] = np.array(p.ref_text)
        for tag, trim in (("preproc", False), ("preproc_notext", True)):
            x = load_audio(path, SR)
            rms = float(np.sqrt(np.mean(x ** 2)))
            if 0 < rms < 0.1: x = x * 0.1 / rms
            if trim: x = trim_long_audio(x, SR, trim_threshold=20.0)
            x = remove_silence(x, SR, mid_sil=200, lead_sil=100, trail_sil=200)
            arrs[f"{name}__{tag}"] = np.asarray(x, np.float32).reshape(-1)
    np.savez(f"{OUT}/ref_tokens_clips.npz", **arrs)

if "gen" in STAGES:
    TEXT = "اتفقنا نعمل ال meeting بكرة الصبح، فياريت كل واحد يجهز ال presentation بتاعته."
    cap = []
    orig = ov.OmniVoice._generate_iterative
    def wrap(self, task, cfg):
        r = orig(self, task, cfg); cap.append(r[0].clone()); return r
    ov.OmniVoice._generate_iterative = wrap
    sp = next(s for s in speakers if s.speaker_id.lower().startswith("mohammed") or s.speaker_name.lower().startswith("mohammed"))
    wav = tts.synthesize(TEXT, speaker=sp.speaker_id, num_step=16, position_temperature=0.0, class_temperature=0.0)
    tokens = cap[0].cpu().numpy().astype(np.int16)
    p = preset_prompt(sp)
    with torch.no_grad():
        raw = model.audio_tokenizer.decode(cap[0].unsqueeze(0)).audio_values[0].cpu().numpy().reshape(-1)
    np.savez(f"{OUT}/gen_tokens.npz", tokens=tokens, speaker=np.array(sp.speaker_id), text=np.array(TEXT),
             normalized=np.array(tts.normalizer.normalize(TEXT)), num_step=np.int32(16))
    np.savez(f"{OUT}/postprocess.npz", tokens=tokens, raw=raw.astype(np.float32),
             wav=np.asarray(wav, np.float32).reshape(-1), ref_rms=np.float32(p.ref_rms))
print("done", STAGES)
