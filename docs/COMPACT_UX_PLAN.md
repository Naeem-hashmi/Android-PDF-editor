# Compact accessible workflows — 0.20

Operate/read refinement of the existing red Material 3 identity. Keep labels and state semantics, 48dp targets, safe insets, system Back, and protected signing. User explicitly requested implementation.

- Replace centered action dialogs with compact top-right menu panels, an X over the menu-trigger position, icons, and a focusable outside-close surface. Preserve modal accessibility focus; forms/confirmation dialogs remain dialogs. Avoid stacked menus by replacing the current panel when entering a submenu.
- Use full-width setting rows, exposed dropdown selectors, compact supporting text and progressive disclosure. Keep offline Tesseract configuration distinct from provider/model setup. Dark backgrounds become near black; retain readable foreground roles. Refresh the Pagewell launcher mark.
- Normalize folder rows before display and open directories inside Pagewell. Source/type and task-status tabs sit beneath headers. Add saved/empty/failed/pending filters to OCR page results.
- Send continuous configured-size OCR batches (last batch may be shorter), skip checkpointed pages on resume, and never silently fan out to single-page requests. Bound encoded payloads through per-image budgets; fail clearly rather than dropping pages or inventing results.
- PDF header: OCR, tools, contrast, More. Page mode becomes a saved preference/toggle in More; search/share/rename/go-to live there. Source menus expose HTML web preview directly, compact font controls, and reading/editing icons. Compact update progress visually while preserving full accessible downloaded/remaining/ETA labels.
- Improve DOCX flow spacing and print section geometry using actual page settings. Exact Microsoft Office pagination, floating shapes and arbitrary advanced layout cannot be guaranteed by this native converter; do not claim pixel-identical output.

Validation: meaningful batch/resume/folder/status/filter/settings/menu/progress tests; full suite and lint; updater-enabled R8 APK and payload/size checks before push; native phone + dark/130%-font tablet screenshots and independent bounded finish review. Real TalkBack, authenticated providers and OEM install/scan behavior remain real-device/account checks.

References fetched: Android Developers Compose menus (https://developer.android.com/develop/ui/compose/components/menu), tabs (https://developer.android.com/develop/ui/compose/components/tabs), and accessibility semantics (https://developer.android.com/develop/ui/compose/accessibility/semantics). Native Material dropdown selectors carry selected state; action popups add an explicit full-window outside-close target for the user's modal accessibility requirement. Pinch zoom stays visual; zoom/reset remain available as page accessibility actions.

Independent code review corrected activation-state persistence and menu-origin isolation, including FABs/direct text triggers and Reader replacement submenus. Native capture coverage includes 17 views per device, plus a real generic-MIME recent-folder routing test and a real-JPEG continuous-batch test (provider transport injected; no network/key charge).

The finish review required the same explicit accessible outside-close surface for expanded settings selectors. The Material read-only field/menu anchor and native radio choice rows now use the shared focusable compact popup; a seventeenth native capture verifies the expanded provider selector and actual active-window exclusion.
