# Mov — تعديل التصميم: عميل أونلاين (يحل محل الأوفلاين)

**السبب:** قياس التابلت (Snapdragon 7s Gen 2) أثبت إن التوليد على CPU بطيء (RTF 15–25x). الـSpace بيشتغل على GPU، فالتطبيق يبقى عميل للـSpace بتاع Mo الخاص `egyup/movoice`.

**الباقي زي ما هو:** كل مميزات VoiceTut-TTS (19 صوت، استنساخ بملف/ميك + نص اختياري، عربي/إنجليزي، شريط تشكيل، النص المقروء، جملة عشوائية، عداد 3000، جودة سريع/متوازن/أعلى، num_step/guidance/speed، تطبيع، توليد + بث، موجة + تشغيل + حفظ، مقاييس RTF/المدة/الإجمالي/أول صوت). واجهة Compose عربي RTL فاتح/داكن.

**الجديد:**
- الاتصال بـGradio API للـSpace (private) برأس `Authorization: Bearer <token>` على كل طلب (call, upload, file).
- التوكن يلصقه Mo في شاشة الإعدادات جوه التطبيق، يتخزن مشفّر بـAndroid Keystore (AES-GCM)، ولا يظهر في كود/لوج/محادثة.
- رابط الـSpace قابل للتعديل (الافتراضي `https://egyup-movoice.hf.space`).
- الأوفلاين (`feat/offline-tts`) محفوظ، مش في هذا الإصدار.

**العقد (من كود السيرفر `voicetut_tts/server.py`):**
- `POST /gradio_api/call/{info|normalize|synthesize|stream}` body `{"data":[...]}` → `{"event_id"}`؛ `GET .../{event_id}` SSE (`event: complete|generating|error`).
- `synthesize/stream` data = `[text, language(arz|en), voice_mode(preset|clone), speaker, ref_audio(FileData|null), ref_text, num_step, guidance, speed, normalize]`؛ الرد `[FileData, metrics{total,generation,audio,rtf,ttfa,chunks,vram_gb,files?}]`.
- البث: أحداث `generating` بتيجي كـdiffs؛ `metrics.files` تراكمي بمسارات كل الأجزاء. الملف: `GET /gradio_api/file={path}`.
- الرفع: `POST /gradio_api/upload` multipart `files` → `["/tmp/gradio/..."]` ثم FileData `{path, meta:{_type:"gradio.FileData"}}`.
- حدود السيرفر: النص ≤3000، num_step 4–64، guidance 0–6، speed 0.5–2.
