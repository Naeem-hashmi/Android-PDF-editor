# Pagewell 0.21 refinement

Preserve the accepted minimal native UI and modal accessibility. User explicitly requests implementation.

1. Direct header Edit; while editing offer Preview/Text view instead, including More. Keep Save and Save as.
2. OCR hierarchy: recognition → AI overview → model setup/testing; Back pops one level. Put discovery/filtering in its own group, and test/apply in setup. Test the selected batch size rather than assuming a single-page test proves batching.
3. Opt-in bounded on-device diagnostics: provider/status/stage/page count and timings, explicit optional raw response capture, no keys/images/request document bodies; copy and clear locally. Explain document response sensitivity.
4. Improve batch protocol with Gemini JSON schema, explicit finish/error details, current key-specific discovery, known retired/non-OCR exclusion, per-model reported output budgets, explicit optional individual recovery of a failed group followed by a return to batches; persist the recovery queue and use request-local attachment IDs mapped to document pages. Authentication/quota/network/server failures do not fan out.
5. Swipe file/task content between tabs with accessible next/previous-tab actions. Folder entry stays in its current tab and retains a per-tab directory stack.
6. Darker card/container roles, brighter primary text/icons, differentiated secondary text. Semantically distinct icons; narrower bounded action menus that still fit large fonts.
7. New non-red abstract editable-document/cursor launcher mark, generated asset with provenance.

Evidence: regression tests for hierarchy, header modes, diagnostics redaction/bounds, model filtering/schema/error details, configured-size OCR testing, tab gestures/folder context, theme contrast and menu width. Full suite/lint, R8/payload/size check before push, six-device native matrix with current captures and independent bounded review. Live provider key and exact user batch screenshot remain external evidence; do not infer a production cause from controlled tests.

Status (2026-12-12): all seven implementation items completed; final full CI, six-device native matrix, compressed payload and the scored review fix passed. See [actual validation and remaining live-provider limits](VALIDATION_0_21_0.md).
