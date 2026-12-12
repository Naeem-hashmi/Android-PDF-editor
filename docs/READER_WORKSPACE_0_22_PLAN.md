# Reader workspace 0.22

User-authorized implementation; preserve the current native Material design and accessibility.

1. Recognition: one default engine control, per-document/task method chooser with current/default labels and verified model choices. Explicit offline choice must survive task submission. AI recognition processes page images even when a digital footer exists; preserve user corrections and validated AI results. Tests: mixed scanned/digital pages, method overrides, pause/change/resume.
2. Settings: provider → model discovery (refresh in header) → image test/apply. Batch/image options and usage get dedicated subpages. Retain one-level Back and readable local feedback. Align navigation rows and summaries. Tests: navigation, selection, errors, draft/apply identity.
3. Gestures: full reading/list viewport including empty space; horizontal touch slop, distance/velocity, cancellation and vertical-scroll separation. TalkBack keeps system gestures and explicit next/previous actions. Test slow drags, short flings, empty areas and edge pages/tabs.
4. Notes: persistent notes with document/task/page origin, create in reading headers, searchable Notes destination replacing bottom Settings. Settings in primary headers; source opening and unavailable-source errors. Tests: persistence, edit/delete, navigation and unsaved changes.
5. Speech: installed Android TTS engines and their actual voices/languages, sentence-aware input chunks under engine limits, compact player below page controls, seek/previous/next/play/pause, speed/settings, optional next-page autoplay, lifecycle/error handling. Export available text as valid merged WAV with progress/cancel/errors and save picker. No invented engine/voice lists. Tests: segmentation/Unicode, callback state, engine changes/errors, WAV assembly and native service integration.
6. Declutter: Save as only in More, PDF tools/inversion in More, Files folder picker inside Folder tab, compact header search with only relevant actions, actual task-output delete separate from history removal. Test deletion failures and confirmation paths.
7. Updates: real bullet release notes; on a verified foreground download open Android installer once automatically, retain retry if cancelled. Never bypass Android confirmation, unknown-source permission, or package/signature verification. Test completion/lifecycle idempotence and note parsing.

References to check: Android TextToSpeech/TextToSpeechService, voices/getMaxSpeechInputLength/synthesizeToFile/UtteranceProgressListener; Compose drag/swipe/fling guidance. Full suite/lint, compressed APK and OCR payload checks before code push; native phone/tablet matrix and bounded independent UI review before release. Live Gemini and physical TalkBack results remain distinct from controlled tests. Do not self-approve protected signing.

Official API references consulted for implementation:

- https://developer.android.com/reference/android/speech/tts/TextToSpeech — installed engines, voices, maximum input, synthesis to a file.
- https://developer.android.com/reference/android/speech/tts/UtteranceProgressListener — sentence completion, range and failure callbacks.
- https://developer.android.com/reference/android/speech/tts/TextToSpeechService — deterministic test-only Binder engine and bounded synthesis callbacks.
- https://developer.android.com/develop/ui/compose/touch-input/pointer-input/drag-swipe-fling — platform touch slop, horizontal dragging and velocity.
- https://developer.android.com/develop/ui/views/touch-and-input/gestures/movement — device-density independent movement and velocity tracking.

Speech is tied to the current reading screen; navigating away releases its engine connection. WAV export is a cancellable foreground screen operation, not an audio background service. Android voice providers govern online-voice transfers. Notes are local and excluded from Android backup under the app's existing policy. Task-data deletion never claims to delete the original imported document. Android's installer and Play Protect remain authoritative; automatic handoff does not mean silent installation.
