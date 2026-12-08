# Minimal reader and OCR redesign

Requested outcome: fewer visible controls, direct reading, accessible editing and actionable OCR failures.

1. Reading headers: filename + Find + More. Edit file, reading preferences, copy/share/export and processing controls live in More. Editing headers: editing mode, Save and Save as; keep icons labelled and modal menus closable. Default reading granularity, editor granularity and opening view are saved in Documents settings.
2. Text extraction tasks open their reader directly from tool completion, task rows, home and notifications. Other tasks open their single output when available. Retain task details as a fallback for multi-output/non-reading work; task history supports background processing/recovery, so do not delete completed tasks automatically.
3. Reader displays page-specific failure/retry inline and offers pause/resume, page results, current-settings retry and export in More. Do not discard saved pages or alter an active task's model implicitly.
4. Expose one Recognize text OCR tool, with hidden compatibility routes for old tool IDs. Use saved engine/defaults. AI needs no document-language selector. Preserve offline searchable-PDF generation as an advanced output; AI text has no trustworthy word boxes.
5. Model discovery: OpenRouter supplies image input/text output and expiration metadata. Gemini's Model schema supplies supportedGenerationMethods, not an image/OCR-capability flag. Never claim generateContent alone confirms OCR support. Use real user-triggered sample-image OCR verification before enabling a selected model, remember successful tests per encrypted-key identity and model, and surface provider HTTP/response errors. Do not invent model versions, auto-charge by probing every model, or display fabricated balances.
6. Group AI settings into provider/key, model verification, default method and collapsed advanced/usage sections. Maintain touch targets, explicit labels, state descriptions, live status and cancellation handling.
7. Verify settings persistence, direct task routing, a single OCR entry point, reading/editing headers, reader retries, model metadata filtering and real sample response validation. Run the full suite, lint, release compression checks and native matrix before release. No approval bypass.

Play Protect screenshot: App scan recommended / has not seen this app before. This is a reputation/scan prompt, not an observed harmful-app verdict. Recommend Scan app; do not disable Play Protect or claim code can suppress it. Stable signing and reviewed Play distribution remain the distribution path.

Research: https://ai.google.dev/api/models and https://openrouter.ai/docs/api/api-reference/models/get-models.

## ShapeUI review

Applied engineering-suite-shape-ui planning and native Android guidance to the existing Material 3 interface. The established red/neutral palette and system typography remain authoritative. The implementation review focuses on task completion, clear icon labels/states, 48dp touch targets, scalable text, light/dark color roles, modal focus boundaries, real progress/errors, and avoiding repeated controls. Tablet roots use a navigation rail; phone roots retain the navigation bar. Tool grids widen with font scale; OCR choices reuse the wrapping, selectable ChoiceChips component.

The plugin launcher is not mounted in this Cloud workspace; its context command could not run. Existing code, screenshots and this brief supplied the context. Capture and review are bounded: one batched phone/tablet inspection, one material-fix batch and one confirmation at most. Native emulator artifacts include reader, editor, settings, document defaults, AI setup and home. The tablet variant uses dark mode and 130% system font scale. Physical TalkBack/hardware interaction and authenticated provider OCR still require real-device/account checks.

Independent code review identified and prompted fixes for reader system-Back persistence, page-specific inline errors and mutually exclusive export selection. These receive regression coverage before native visual review.

Android Open with: one supported document opens directly after the navigation graph is ready, images enter scan review, and several files use one labelled file list with a Close action. Metadata is loaded off the UI thread. Regression tests cover cold-start navigation, multiple-file selection and unsupported-file dismissal.
