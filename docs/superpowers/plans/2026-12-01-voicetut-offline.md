# Mov (VoiceTut-TTS offline) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A free Android APK that runs VoiceTut-TTS (presets, cloning, Egyptian/English text) fully offline after a one-time ~1.2 GB model download.

**Architecture:** Python tooling converts/quantizes the model (two 14-layer ONNX halves, 8-bit weight-only, fp32 audio heads, embeddings outside the graph) and generates golden data from the reference Python packages. A Kotlin core (normalizer, tokenizer, duration estimator, audio preprocessing, codec runner, masked-diffusion generator, post-processing) must match the goldens; a Compose UI sits on top. A benchmark APK on Mo's tablet gates the UI work.

**Tech Stack:** Python (`omnivoice`, `voicetut_tts`, onnx, onnxruntime), Kotlin, Jetpack Compose M3, ONNX Runtime Android, GitHub Actions, GitHub Releases.

**Spec:** `docs/superpowers/specs/2026-12-01-voicetut-offline-design.md`

## Global Constraints

- Package `net.iegy.mov`, minSdk 26, ABI `arm64-v8a` only, debug-signed in CI, UI RTL-first Arabic (Egyptian), light + dark.
- Generation defaults: num_step 16 ("سريع") / 32 ("متوازن", "أعلى جودة"), guidance 2.0, t_shift 0.1, layer_penalty 5.0, position_temperature 5.0, class_temperature 0.0, denoise true, chunk 15 s / threshold 30 s, pad/fade 0.1 s; 24 kHz output; text limit 3000 chars.
- Backbone: coreA (layers 0–13) + coreB (14–27 + norm + audio_heads), `MatMulNBits` 8-bit, block 32, symmetric, `/audio_heads/MatMul` kept fp32. Quality gate vs fp32 on real inputs: top-1 agreement ≥ 97%, KL ≤ 0.001.
- Reference audio: recommended 3–10 s, max 20 s; ref text optional (UI strongly encourages it); no ASR in app.
- Zero network use after model download; no telemetry, accounts, or uploads. Models hosted as GitHub Release assets of `iegy/Mov` (each file < 2 GB) with a manifest of sha256.
- In-app attribution for OmniVoice/k2-fsa, Higgs audio tokenizer, VoiceTut; non-commercial notice; consent line on the cloning screen.
- Git: never add `Co-Authored-By` lines. Python is the oracle for every parity gate.

## Review Focus

- Empty / whitespace-only text, or text over 3000 chars → clear Arabic error, no crash, counter turns red.
- Mixed Arabic/English/digits/URLs/emails and non-verbal tags in one sentence → normalizer + tokenizer match Python exactly.
- Reference audio edge cases: <1 s, silent, >20 s, stereo, 44.1/48 kHz, mp3/m4a/ogg, mic recording → decoded and preprocessed identically to Python or rejected with a clear message.
- Screen off / app backgrounded / low-RAM kill mid-generation → foreground service keeps running; on process death the UI recovers without a corrupt voice library.
- Interrupted or corrupted model download → resumes; wrong sha256 is deleted and re-fetched, never loaded.
- A single very long sentence with no punctuation (>30 s of audio) → chunking still produces audio, no OOM.

---

## Phase A — Model tooling (Python, runs in the sandbox)

### Task 1: Reproducible model build

**Files:**
- Create: `tools/model-conversion/export_halves.py`, `build_nbits.py`, `capture_real_inputs.py`, `eval_variants.py`, `build_all.sh`, `README.md` (copied/cleaned from `/home/claude/scripts/{export_halves,build_nbits,capture,eval_variants}.py`)
- Test: `tools/model-conversion/tests/test_quality_gate.py`

**Interfaces:**
- Produces: `out/coreA_nb8.onnx`, `out/coreB_nb8.onnx`, `out/text_embed_fp16.npy`, `out/audio_embed_fp32.npy`, `out/codebook_offsets.npy`, `out/real_inputs.npz`; `build_all.sh <voicetut_dir> <out_dir>` builds all of them.

- [ ] **Step 1:** Write `test_quality_gate.py::test_nb8_meets_gate` asserting `agreement >= 0.97` and `kl <= 0.001` computed by `eval_variants.compare(fp32_dir, nb8_dir, real_inputs)`.
- [ ] **Step 2:** Run `pytest tools/model-conversion/tests -k nb8` → FAIL (module not present).
- [ ] **Step 3:** Move the scripts, parameterize paths via CLI args, expose `eval_variants.compare(...) -> dict(agreement=float, kl=float)`.
- [ ] **Step 4:** Run `build_all.sh` then the test → PASS (expected ≈ 0.978 / 0.0002).
- [ ] **Step 5:** Commit `feat(tools): reproducible nb8 model build`.

### Task 2: Golden data generator

**Files:**
- Create: `tools/golden/gen_golden.py`, `tools/golden/sentences_ar_en.txt` (≥ 300 lines incl. numbers, dates, currency, emails, tags, mixed script, diacritics), `tools/golden/ref_audio/` (≥ 10 clips: quiet, long silence, stereo, 44.1 kHz, 48 kHz, >20 s)
- Output: `golden/{normalization.jsonl, tokenizer.jsonl, duration.jsonl, ref_tokens_presets.npz, ref_tokens_clips.npz, gen_tokens.npz, postprocess.npz}`

**Interfaces:**
- Produces (consumed by Kotlin tests): `normalization.jsonl` lines `{"in": str, "out": str}`; `tokenizer.jsonl` `{"text": str, "ids": [int]}`; `duration.jsonl` `{"text": str, "ref_text": str, "ref_tokens": int, "target_tokens": int}`; `ref_tokens_*.npz` arrays `[8,T]` int16; `gen_tokens.npz` (deterministic, position/class temp 0, 16 steps, one fixed sentence+voice) arrays `[8,T]`; `postprocess.npz` pairs `tokens → float32 wav`.

- [ ] **Step 1:** Write `tests/test_golden_shapes.py` asserting each output exists, ≥ 300 normalization/tokenizer rows, 19 preset token arrays with shape `[8,T]`, ≥ 10 clip arrays.
- [ ] **Step 2:** Run → FAIL.
- [ ] **Step 3:** Implement `gen_golden.py` calling `voicetut_tts` / `omnivoice` directly (no re-implementation).
- [ ] **Step 4:** Run generator + test → PASS. Commit `feat(tools): golden data generator`.

### Task 3: Release packager

**Files:**
- Create: `tools/release/make_release.py`, `tools/release/test_make_release.py`
- Output: `release/manifest.json` + files.

**Interfaces:**
- Produces: `manifest.json` = `{"version":1,"files":[{"name":str,"size":int,"sha256":str,"url":str}]}`; every file < 2 GB; includes backbone halves, embeddings, offsets, fp16 codec encoders, decoder, preset ref tokens + `references.json`, tokenizer files.
- Test: `test_manifest_matches_files` recomputes sha256 and sizes; `test_each_file_under_2gb`.

- [ ] Steps: write tests → run (FAIL) → implement `make_release(out_dir, release_dir, base_url)` → run (PASS) → commit `feat(tools): release packager and manifest`.

## Phase B — Android scaffold and benchmark gate

### Task 4: Project scaffold + CI

**Files:**
- Create: Gradle project (`app/`, `core/` pure-Kotlin JVM module, `build.gradle.kts`, `settings.gradle.kts`), `.github/workflows/android.yml` (assemble debug, run `:core:test`, upload APK artifact)
- Test: `core/src/test/kotlin/SmokeTest.kt`

**Interfaces:** Produces module split — `:core` (no Android deps; all parity-tested logic), `:app` (UI, service, ORT, I/O).

- [ ] Steps: failing smoke test → scaffold → `./gradlew :core:test :app:assembleDebug` PASS → push-ready commit `chore: android scaffold and CI`.

### Task 5: Model downloader

**Files:**
- Create: `app/src/main/kotlin/net/iegy/mov/models/ModelStore.kt`, `ManifestParser.kt` (in `:core`: `Manifest`, `parseManifest`)
- Test: `core/.../ManifestParserTest.kt`, `app/src/test/.../ModelStoreTest.kt` (fake HTTP server)

**Interfaces:**
- Produces: `suspend fun ModelStore.ensureModels(onProgress: (Long, Long) -> Unit): Result<Unit>`; `fun ModelStore.path(name: String): File`; `fun ModelStore.isComplete(): Boolean`.
- Tests: `resumes_from_partial_file`, `wrong_sha256_is_deleted_and_refetched`, `isComplete_false_until_all_verified`.

- [ ] Steps: tests (FAIL) → implement (HTTP Range resume, sha256 verify, files in `filesDir/models`) → PASS → commit.

### Task 6: Benchmark app (GATE)

**Files:**
- Create: `app/src/main/kotlin/net/iegy/mov/bench/BenchActivity.kt`, `BenchRunner.kt`; uses `real_inputs.npz`-derived shapes (cond S=422, uncond S=147) as random-fill tensors of the same shape, plus the real embedding path.
- Test: `app/src/androidTest/.../BenchRunnerTest.kt` (shape/IO only), JVM test for `BenchResult.toJson()`.

**Interfaces:**
- Produces: `data class BenchResult(config: String, steps: Int, threads: Int, accuracyLevel: Int, stepMs: Double, rtf: Double)`; `fun BenchRunner.run(configs: List<BenchConfig>): List<BenchResult>`; writes `bench_results.json` to app external files and shows text on screen.
- Matrix: threads {4,5,6,7}, `accuracy_level` {0,1,4}, steps {16,32}, ref tokens full vs trimmed.

- [ ] Steps: JSON test (FAIL) → implement → build APK via CI → **Mo runs on tablet and sends JSON**.
- [ ] **GATE:** if best RTF at 16 steps for a ~6 s sentence > 10× → stop, present numbers + options to Mo; Phase C (non-speed parts) may continue, Phase D waits.

## Phase C — Kotlin core with parity gates (`:core`, JVM tests against `golden/`)

### Task 7: Text normalizer
- Create `core/.../text/Normalizer.kt`, `Lexicon.kt` (loads `diacritics.csv`, `names_en_ar.csv` from resources); Test `NormalizerGoldenTest`.
- Produces: `fun Normalizer.normalize(text: String): String`.
- Test: `golden_normalization_100_percent_equal` over `normalization.jsonl`; fails listing first 10 diffs.

### Task 8: Tokenizer (Qwen BPE) + special tokens
- Create `core/.../text/Tokenizer.kt`; Test `TokenizerGoldenTest`.
- Produces: `fun Tokenizer.encode(text: String): IntArray` (incl. non-verbal tags and style/language tokens as Python builds them).
- Test: `golden_ids_equal` over `tokenizer.jsonl`.

### Task 9: Duration estimator
- Create `core/.../text/DurationEstimator.kt`; Test golden `duration.jsonl`.
- Produces: `fun estimateTargetTokens(text: String, refText: String?, refTokens: Int, speed: Float): Int` (empty/null ref text → fallback `("Nice to meet you.", 25)`).

### Task 10: Reference-audio preprocessing
- Create `core/.../audio/RefPreprocess.kt` (resample to 24 k, mono, RMS boost to 0.1, `removeSilence(mid200/lead100/trail200)`, trim >20 s when ref text null, clip to hop multiple); Test vs `ref_tokens_clips` inputs' intermediate arrays exported by Task 2.
- Produces: `fun preprocessRef(pcm: FloatArray, sr: Int, hasText: Boolean): RefAudio(wav24k: FloatArray, refRms: Float)`.
- Test: correlation ≥ 0.999 with Python's preprocessed wave for all clips.

### Task 11: Codec runner (encoders + decoder, ORT)
- Create `app/.../codec/CodecRunner.kt`; instrumentation + JVM-ORT test using x86 onnxruntime.
- Produces: `fun encode(ref: RefAudio): Array<IntArray>` (`[8][T]`); `fun decode(tokens: Array<IntArray>): FloatArray`.
- Test: token match ≥ 99% vs `ref_tokens_clips`; decoder correlation ≥ 0.99 vs `postprocess.npz`. Decide fp16 vs fp32 encoders here (gate wins; margin required for fp16).

### Task 12: Generation loop
- Create `core/.../gen/Scheduler.kt` (time steps with t_shift, per-step unmask counts with remainder on last step), `core/.../gen/MaskedDiffusion.kt`; `app/.../gen/Backbone.kt` (ORT coreA→coreB, embeddings mmap, cond + uncond passes).
- Produces: `fun timeSteps(n: Int, tShift: Float): DoubleArray`; `fun unmaskCounts(total: Int, steps: DoubleArray): IntArray`; `fun cfgScores(c: FloatArray, u: FloatArray, g: Float): FloatArray`; `class Generator { fun generate(req: GenRequest, onStep: (Int)->Unit): Array<IntArray> }`.
- Tests: `scheduler_matches_python_for_n_8_16_32` (values from golden), `deterministic_tokens_equal_golden` (temp 0, 16 steps, ORT, ≥ 99.5% equal tokens), `mask_id_never_selected`.

### Task 13: Post-processing + chunking
- Create `core/.../audio/PostProcess.kt`, `Chunker.kt`; tests vs `postprocess.npz` (correlation ≥ 0.99) and `chunker_splits_30s_text_at_sentence_boundaries`, `crossfade_has_no_clicks`.
- Produces: `fun postprocess(wav: FloatArray, refRms: Float?): FloatArray`; `fun chunkText(text: String, estimatedSeconds: Float): List<String>`.

### Task 14: End-to-end pipeline
- Create `app/.../Pipeline.kt`: `fun synthesize(text, voice, settings, onStream): Wav` tying Tasks 7–13; streaming per sentence.
- Test (instrumentation): preset sentence → wav within RTF budget from Task 6, correlation ≥ 0.95 with Python wav at temp 0.

## Phase D — App

### Task 15: Voices (presets + "أصواتي")
- Create `app/.../voices/VoiceRepository.kt`; `savedVoices` stored as token `.npy` + metadata JSON in `filesDir/voices`.
- Produces: `suspend fun presets(): List<Voice>`; `suspend fun saveCloned(name: String, tokens: Array<IntArray>, refText: String?): Voice`; `fun delete(id)`.
- Tests: `saved_voice_survives_restart`, `partial_write_does_not_corrupt_library` (atomic rename).

### Task 16: Generation service + export
- Create `GenerationService.kt` (foreground, notification with progress), `WavExporter.kt` (MediaStore Downloads, share intent).
- Tests: `exporter_writes_valid_24k_wav_header`, `service_survives_activity_recreate`.

### Task 17: UI (Compose, RTL)
- Create screens: Home (tabs preset/clone), Editor (EG/EN toggle, tashkeel bar, counter, random sentence, normalized-text view), Settings (quality modes, num_step/guidance/speed, normalization toggle), Player (waveform, metrics RTF/duration/total/first-audio), Onboarding download, About/attribution.
- Tests: Compose tests `counter_turns_red_over_3000`, `clone_button_disabled_without_audio`, `ref_text_field_shown_with_hint`, `rtl_layout_direction_is_rtl`.
- **Mockup review with Mo before merging this task.**

### Task 18: Cloning flow
- Create `CloneScreen.kt`, `RefAudioLoader.kt` (file picker + mic recorder → PCM via MediaCodec/AudioRecord), consent line.
- Produces: `fun RefAudioLoader.load(uri: Uri): Result<Pcm(FloatArray, Int)>` with errors for <1 s, silent, undecodable.
- Tests: Review-Focus edge cases (short, silent, stereo, 44.1/48 k, m4a, >20 s warns and trims).

### Task 19: Release verification
- Airplane-mode E2E on tablet (Mo): download once, then generate preset + clone with/without text; collect RTF; CI release workflow attaches APK; README with attribution and license note.
- Checklist file `docs/verification.md` with measured RTF, parity gate results, and Mo's listening sign-off on 5 sentences.

---

Self-review notes: every spec section maps to a task (§5 model → T1/T3/T5, §5 generation → T12/T13, cloning → T10/T11/T18, UI → T17, service/export → T16, gates §6 → T7–T13, speed gate §7 → T6, success criteria §8 → T19). Names are consistent across tasks (`RefAudio`, `Generator`, `Manifest`).
