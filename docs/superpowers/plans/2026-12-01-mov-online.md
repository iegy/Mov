# Mov Online Client Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: superpowers:executing-plans. Steps use checkbox syntax.

**Goal:** Android app (net.iegy.mov) that gives every VoiceTut-TTS feature by calling Mo's private HF Space `egyup/movoice` through its Gradio API.
**Architecture:** `:core` (pure JVM, tested against a fake local HTTP server) holds the Gradio client, SSE/diff parsing, text/WAV helpers. `:app` holds Keystore token storage, ViewModel, Compose RTL UI, player.
**Tech Stack:** Kotlin 2.0.21, Compose M3, java.net.HttpURLConnection, org.json (compileOnly in core, testImplementation), coroutines, MediaPlayer/AudioTrack.
**Spec:** docs/superpowers/specs/2026-12-01-mov-online-delta.md (supersedes the offline design for direction; UI per the offline design §UI).

## Global Constraints
- All user-facing text Egyptian Arabic, RTL. minSdk 26, arm64-v8a, package net.iegy.mov.
- Token never in code/logs/URLs; only `Authorization: Bearer`. No Co-Authored-By lines in commits.
- Server limits: text ≤3000, num_step 4–64, guidance 0–6, speed 0.5–2. Languages `arz`/`en`.

## Review Focus
- Token absent/401/expired → clear Arabic error, no crash. 2. ZeroGPU quota error text surfaced. 3. Stream diffs applied in order, no chunk skipped/duplicated. 4. Ref audio >20 s or non-WAV → converted/rejected with message. 5. Private Space file download needs the same Bearer.

### Task 1: SSE + Gradio diff parsing
**Files:** Create `core/.../gradio/Sse.kt`, `GradioDiff.kt`; Test `core/src/test/.../gradio/SseTest.kt`.
**Produces:** `data class SseEvent(val event:String, val data:String)`; `fun parseSse(text:String): List<SseEvent>`; `fun applyDiff(base:Any?, diff:JSONArray): Any?` (actions replace/append/add/delete on JSON path).
- [ ] Tests: multi-event parse (`event: generating`/`complete`, blank-line separated, `data:` multi-line); diff replace on list index, append to string, add key, delete key.
- [ ] Run → FAIL; implement; run → PASS; commit.

### Task 2: SpaceClient (info, normalize, upload, synthesize, stream, download)
**Files:** Create `gradio/Models.kt`, `gradio/SpaceClient.kt`; Test `SpaceClientTest.kt` (com.sun.net.httpserver fake).
**Interfaces:** `class SpaceClient(baseUrl:String, token:String)`; `suspend fun info(): SpaceInfo`; `suspend fun normalize(text,lang):String`; `suspend fun upload(name:String, bytes:ByteArray):FileRef`; `suspend fun synthesize(req:SynthRequest):SynthResult`; `fun stream(req):Flow<StreamChunk>`; `suspend fun download(path:String):ByteArray`. `class SpaceException(val kind:Kind,msg)` with Kind {Auth, Quota, Server, Network, Bad}.
- [ ] Tests: Bearer header on every request; call→event_id→SSE complete parsing for info (speakers parsed), normalize, synthesize (FileData+metrics); upload multipart returns path and is used as `{"path":..,"meta":{"_type":"gradio.FileData"}}`; stream with generating diffs yields chunks in order using `metrics.files`; 401→Auth; error event containing "ZeroGPU"→Quota; 500→Server.
- [ ] FAIL → implement → PASS → commit.

### Task 3: Text, params, WAV helpers
**Files:** `core/.../text/Tashkeel.kt` (MARKS, `insertMark(text,sel,mark)`, `stripDiacritics`), `core/.../model/Params.kt` (`Params`, presets fast16/balanced32/best64, `clamp`), `core/.../audio/Wav.kt` (`parseWav(bytes):Pcm`, `peaks(pcm,n):FloatArray`, `toWav16(short[],sr)`), tests.
- [ ] Tests incl. char counter 3000 cap, preset detection, peaks length n and range 0..1, wav roundtrip.
- [ ] FAIL → implement → PASS → commit.

### Task 4: App plumbing — token store, settings, ViewModel
**Files:** `app/.../data/TokenStore.kt` (Keystore AES-GCM in SharedPreferences), `Prefs.kt` (space URL, theme, params), `MovViewModel.kt` (state: voices, text, language, mode, speaker, ref audio, params, result, metrics, normalized text, error, busy; actions generate/stream/normalize/random/cancel).
- [ ] Compile `:app:assembleDebug`; unit-test ViewModel-free logic in core where possible; commit.

### Task 5: Compose UI
Screens: Home (editor + tashkeel bar + counter + random + normalized view, voice panel presets/clone, quality card, generate/stream), Result (waveform player, metrics, save), Settings (token, URL, theme, connection test). Light/dark, RTL, M3.
- [ ] Build debug APK; screenshot-free review by reading composables; commit.

### Task 6: Player, waveform, save, clone input
MediaPlayer playback of wav bytes, streaming chunk queue via AudioTrack; waveform Canvas from `peaks`; save via MediaStore Music/Mov; ref audio pick (OpenDocument) + mic record (MediaRecorder→WAV 24 kHz via AudioRecord).
- [ ] Build; commit.

### Task 7: CI, release, deliver
- [ ] `./gradlew :core:test :app:assembleDebug`; push branch; send APK to Mo.
