# Optional live Gemini verification

The ordinary suite uses controlled responses and does not spend provider quota. `GeminiLiveCheckTest` is skipped unless explicitly enabled. Live results must be reported separately; a mock pass is not a live pass.

Add `GEMINI_API_KEY` securely in the selected Codex Cloud environment's **Secrets**, scoped to `generativelanguage.googleapis.com`. Never paste the value in chat, commit it, put it in Gradle properties/arguments, or package it in an APK. The current task could not save this optional requirement: the onboarding draft returned `draft_not_editable`. The running machine reported no Gemini key binding. Recheck presence only after the user updates environment settings; a saved configuration alone is not a tested binding. A proxy-backed value can be opaque and must be used through its supported HTTPS route.

The live check makes one model-discovery operation (following provider pagination when present) and at most **two recognition requests** (one synthetic page and ten synthetic attachments). Provider billing/quota applies. It tests the actual `AiOcrClient` request/schema/parser, including attachment IDs 1–10 mapping to document pages 11–20. It does not claim a dense ten-page real document will fit a model's output limit. An optional non-secret `GEMINI_OCR_MODEL` must exactly match a current returned model; otherwise a returned Flash candidate is selected. No provider exception body or key is printed.

Generate only synthetic input outside the repository:

```sh
python3 - <<'PY'
from PIL import Image,ImageDraw,ImageFont
from pathlib import Path
p=Path('/tmp/pagewell-live-ocr');p.mkdir(exist_ok=True)
im=Image.new('RGB',(1200,400),'white')
ImageDraw.Draw(im).text((50,140),'PAGEWELL 123',font=ImageFont.truetype('DejaVuSans-Bold.ttf',100),fill='black')
im.save(p/'sample.jpg',quality=95)
PY
PAGEWELL_RUN_LIVE_OCR=1 bash /workspace/.android-pagewell/gradle.sh -I /workspace/.android-pagewell/ocr-source-fallback.init.gradle testDebugUnitTest --tests '*GeminiLiveCheckTest'
```

Do not print environment values or enable shell tracing. Do not use real user documents for this check. The key remains environment-only; production app users configure their own encrypted key on the phone.

## Provider references checked

- https://ai.google.dev/api/models — provider model discovery and output token limits.
- https://ai.google.dev/api/generate-content — `responseMimeType`, `responseJsonSchema` and `maxOutputTokens`.
- https://ai.google.dev/gemini-api/docs/deprecations — known shut-down models and redirected aliases. The API may list an alias that AI Studio no longer offers; listing is not proof of access or suitability. Current unknown compatible candidates still require a real image test before Apply. Known retired Gemini 1.x/2.0 and deprecated 2.5 Pro/Flash aliases are excluded; 2.5 Flash-Lite remains a candidate when actually returned, since its availability is key-dependent.
