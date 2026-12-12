---
name: Pagewell
description: Compact, accessible native Android document tools
colors:
  light-primary: "#B3261E"
  light-primary-container: "#FFDAD6"
  light-on-primary-container: "#410002"
  light-secondary: "#775652"
  light-secondary-container: "#FFDAD6"
  light-on-secondary-container: "#2C1512"
  light-tertiary: "#6F5C2E"
  light-tertiary-container: "#FAE0A6"
  light-on-tertiary-container: "#241A00"
  light-background: "#FFFBFF"
  light-on-background: "#201A19"
  light-surface: "#FFFBFF"
  light-on-surface: "#201A19"
  light-surface-variant: "#F5DDDA"
  light-on-surface-variant: "#534341"
  light-outline: "#857371"
  light-surface-container-high: "#F9EBE9"
  light-surface-container: "#FCF0EE"
  light-on-primary: "#FFFFFF"
  light-on-secondary: "#FFFFFF"
  light-on-tertiary: "#FFFFFF"
  dark-primary: "#FFB4AB"
  dark-on-primary: "#690005"
  dark-primary-container: "#20202B"
  dark-on-primary-container: "#F7F8FC"
  dark-secondary: "#E7BDB7"
  dark-on-secondary: "#442926"
  dark-secondary-container: "#171B24"
  dark-on-secondary-container: "#F7F8FC"
  dark-tertiary: "#DDC48C"
  dark-on-tertiary: "#3D2E04"
  dark-tertiary-container: "#242116"
  dark-on-tertiary-container: "#FFEDBA"
  dark-background: "#050506"
  dark-on-background: "#F7F8FC"
  dark-surface: "#050506"
  dark-on-surface: "#F7F8FC"
  dark-surface-variant: "#111318"
  dark-on-surface-variant: "#BDC2CE"
  dark-outline: "#A08C8A"
  dark-surface-container-high: "#201C1E"
  dark-surface-container: "#141214"
  dark-surface-container-lowest: "#000000"
  dark-surface-container-low: "#0D0C0E"
  dark-surface-container-highest: "#20232A"
  dark-cta: "#C62828"
  launcher-background: "#10142D"
typography:
  title-large:
    fontFamily: "Android default sans-serif"
    fontSize: "22sp"
    fontWeight: 600
    lineHeight: "28sp"
  title-medium:
    fontFamily: "Android default sans-serif"
    fontSize: "16sp"
    fontWeight: 600
    lineHeight: "24sp"
  title-small:
    fontFamily: "Android default sans-serif"
    fontSize: "14sp"
    fontWeight: 500
    lineHeight: "20sp"
  body-large:
    fontFamily: "Android default sans-serif"
    fontSize: "16sp"
    fontWeight: 400
    lineHeight: "24sp"
  body-medium:
    fontFamily: "Android default sans-serif"
    fontSize: "14sp"
    fontWeight: 400
    lineHeight: "20sp"
  body-small:
    fontFamily: "Android default sans-serif"
    fontSize: "12sp"
    fontWeight: 400
    lineHeight: "16sp"
rounded:
  menu: "8dp"
  note: "12dp"
  scan: "16dp"
  empty-illustration: "28dp"
spacing:
  icon-gap: "8dp"
  supporting-gap: "12dp"
  content-inset: "16dp"
  target-minimum: "48dp"
  primary-minimum: "56dp"
components:
  button-primary:
    backgroundColor: "{colors.light-primary}"
    textColor: "{colors.light-on-primary}"
    typography: "{typography.title-medium}"
    height: "56dp minimum"
    width: "100%"
  button-primary-dark:
    backgroundColor: "{colors.dark-cta}"
    textColor: "{colors.light-on-primary}"
    typography: "{typography.title-medium}"
    height: "56dp minimum"
  button-secondary:
    height: "48dp minimum"
  action-menu:
    rounded: "{rounded.menu}"
    width: "320dp maximum; 88% of available width"
    padding: "8dp vertical"
  action-menu-row:
    height: "48dp minimum"
    width: "100%"
  setting-select:
    width: "100%"
  setting-action-row:
    height: "80dp minimum"
    width: "100%"
    padding: "12dp vertical; 16dp horizontal"
  search-header-field:
    typography: "{typography.title-medium}"
    height: "48dp minimum"
    width: "100%"
  choice-selected:
    backgroundColor: "{colors.light-primary-container}"
    textColor: "{colors.light-on-primary-container}"
    padding: "16dp"
  information-note:
    backgroundColor: "{colors.light-tertiary-container}"
    textColor: "{colors.light-on-tertiary-container}"
    rounded: "{rounded.note}"
    padding: "12dp"
---

# Design System: Pagewell

## Overview

**Creative North Star: "Accessible document workspace"**

Pagewell uses native Android controls with a red Material 3 fallback UI accent and a separate midnight-indigo, ivory and cyan launcher identity. The interface serves reading, editing, scanning and document management through compact, labeled actions. Minimalism means reducing competing controls and revealing advanced settings when needed while keeping accessibility intact.

This is a code-led record of the incumbent system and the approved compact refinement, not a new visual world or an approved visual comp. The direction is recorded in [the compact UX plan](docs/COMPACT_UX_PLAN.md) and [the 0.21 refinement plan](docs/REFINEMENT_0_21_PLAN.md), extended by the user-authorized 0.22 navigation, notes, speech and recognition patterns below. No PRODUCT.md was present at extraction. The launcher uses generated interlocking document ribbons with a separate cursor, replacing the book/red mark; its generated origin, packaging and transparent monochrome alpha mask are recorded in [logo provenance](docs/LOGO_PROVENANCE.md).

**Key Characteristics:**
- Native Material 3 controls with red fallback accents and a distinct non-red launcher mark.
- Near-black dark cards and containers with bright primary text/icons and differentiated secondary text.
- Compact visible controls, labeled actions and accessible state.
- Progressive disclosure and adaptive navigation.

## Colors

### Primary
The light primary is a deep document red. The dark primary is a readable pale coral, while major calls to action retain a deeper red through `LocalCtaColors`. Use paired `on*` roles for foregrounds. The launcher background has its own sampled midnight-indigo asset token; this asset change does not replace the UI accent.

The launcher artwork uses ivory and electric-cyan interlocking document ribbons with a tiny mint accent on midnight indigo. Its full-color pixels are generated artwork, not UI theme roles. The monochrome variant is a transparent alpha mask; Android supplies the system-selected tint, and the center stays transparent around the separate cursor.

### Secondary
Muted rose roles support secondary controls in the fallback palette; the effective dark secondary container is a subdued near-black blue. Keep their semantic pairing rather than applying a fixed color across themes.

### Tertiary
Warm ochre roles support information notes and tertiary content; the effective dark tertiary container is subdued, with a warm bright paired foreground. They are part of the incumbent Material palette, not a new decorative accent.

### Neutral
Light surfaces are warm off-white, with brown-black foregrounds. Dark background and surface are near black; the container ladder distinguishes increasingly raised regions. Dark cards and thumbnails use the darker surface variant, selected cards use the subdued primary container, and selection headers use the secondary container. Primary content uses the bright on-surface/on-background roles, including explicit menu and settings icon tints; secondary descriptions use the cooler on-surface-variant role. Dark information notes use the subdued tertiary container with a warm pale foreground. Outline supports boundaries. The frontmatter records the effective theme after runtime overrides, rather than the overridden constructor values.

**The Theme Roles Rule.** Use `MaterialTheme.colorScheme` roles and their paired foregrounds. On Android 12 and later, enabled wallpaper colors replace the brand palette and CTA override; the near-black dark surfaces, subdued primary/secondary/tertiary containers and bright paired foregrounds remain enforced. The frontmatter records fixed fallback colors, not every possible dynamic palette. Material error and other unspecified roles retain library defaults.

## Typography

Use Android's default sans-serif through Compose Material 3 `Typography()`. There is no bundled custom display face. `titleLarge` and `titleMedium` alone are explicitly raised to semibold; other roles retain the Material defaults. Frontmatter records the frequently used default role dimensions, not a replacement type scale. Other library roles remain available.

Titles establish the screen and section hierarchy. Medium body text handles explanations and settings summaries; small body text supports secondary guidance. Action-menu headings use `titleSmall` with heading semantics. Primary buttons use `titleMedium`. Preserve system font scaling and text wrapping; do not convert `sp` values to fixed pixels.

## Layout

Settings use a full-width scrolling column with content insets from the frontmatter. Rows align a leading icon, text, optional short summary and trailing disclosure or state. The section stack is Settings → Text recognition (OCR) → AI OCR → AI model setup; Offline OCR (Tesseract) is a sibling branch for language and quality. AI OCR also links to local OCR diagnostics. Setup groups provider/key controls and an OCR model row. That row opens searchable provider-reported candidates under an Available models header with Refresh models in the header. Continue to model test returns to setup; testing and applying remain separate. Batch and images and Provider usage are dedicated child pages, rather than an expanded advanced block. Testing uses the selected pages-per-request count, and applying requires a successful test. Back returns one level through the child stack.

Per-document Recognition method panels show the current method and the default separately. Offline OCR and available AI configurations are radio choices; Choose AI model opens the same setup hierarchy in a full-screen dialog, while Default recognition settings opens the global branch. The reader requires recognition to be paused before changing method; the panel explains that saved text and edits are kept.

At screen widths below (600dp), primary destinations use a bottom navigation bar. At (600dp) and wider, the same destinations use a navigation rail. The destinations are Tools, Files, Scan, Tasks and Notes. Notes replaces the former Settings destination; Settings is reached from main-screen header actions. Scan remains a direct action, and Tasks can display the active-work count. The outer scaffold reserves navigation space; individual screens handle their own status-bar insets.

Source/type, task-status and OCR-result filters use scrollable tabs below the relevant header. Keep labels single-line and permit horizontal scrolling rather than squeezing all choices into the width. File and task content also accepts horizontal swipes, with explicit Next tab and Previous tab accessibility actions; the shared gesture changes one destination after a drag of at least (48dp), or a same-direction fling of at least (16dp) and (400dp/s), without wrapping. Reader pages and document slides attach this navigation to the full content area when applicable, with Previous page and Next page accessibility actions; editing disables page swipes. Preserve platform touch slop and vertical scrolling/selection behavior. Files retain directory stacks and folder context per source tab; entering a directory stays in that tab. Use safe drawing insets, IME accommodation and scrolling for available space. The native screenshots and font-scaling matrix are validation evidence to collect, not a reason to hard-code device sizes.

**The Compact Target Rule.** Reduce visible clutter without reducing interactive targets below (48dp). Primary actions have a larger minimum. Preserve labels, system Back, selected states and semantic descriptions.

## Elevation & Depth

Material tonal surfaces provide the default depth. The compact action panel uses tonal elevation (3dp) and shadow elevation (6dp), also found on the shared action surface. Do not invent CSS shadows as native design tokens: Android renders elevation according to platform behavior. Theme-aware container roles provide separation in the near-black theme.

## Shapes

Use Material component shapes unless the source supplies a specific shape. Action panels and page thumbnails share gently rounded menu corners; information notes have softer note corners. The scan action uses the scan radius, the empty-state illustration container the larger illustration radius. Add-pages FABs and the menu close button are circular. These observed shapes do not replace the entire Material shape scale.

## Components

### Buttons and icons
Primary buttons are full-width, use the CTA override when available and have the primary minimum height. Secondary actions use native outlined buttons with the minimum touch height. Optional icons precede labels with the icon gap. Native Material controls supply pressed, focused and disabled states; preserve them rather than substituting decoration. Use outlined Material icons in menus and settings, filled variants for selected primary destinations, and auto-mirrored assets where provided. Decorative icons have null descriptions; icon-only actions have meaningful labels.

### Action panels
`ActionDialog` is a focusable native popup with a compact panel, not a centered action chooser. The close X occupies the activating control's location when origin bounds are known; without an origin it sits at the top end. The panel aligns to the end and opens above lower-screen triggers when needed. Its width is capped by the component token and uses (88%) of available width after placement padding; long content scrolls within the remaining vertical space. Rows retain full-width native targets and wrapping labels for enlarged fonts. Its heading has pane-title and heading semantics.

The full-window outside area is a focusable dismissal action labeled “Outside menu. Double tap to close”; the X is separately labeled “Close menu.” Maintain modal accessibility focus, system dismissal, traversal order and trigger-origin isolation. Entering a submenu replaces the current panel. Forms and confirmations retain native dialogs.

### Settings and fields
`SettingSelect` keeps a read-only Material outlined field, `ExposedDropdownMenuBox`, a leading icon and a native noneditable `menuAnchor`. Opening it presents the shared focusable compact `ActionDialog` popup rather than an inner `ExposedDropdownMenu`. The trailing arrow has a (48dp) anchor region; the popup places its labeled close X over that region. Native `DropdownMenuItem` choice rows expose radio-button role and selected state. The popup provides the accessible full-window outside-close target and an explicit Close menu row. `SettingActionRow` is a full-row button with an aligned leading icon (24dp), a weighted text column and trailing chevron or expansion icon. It has a minimum height of (80dp), horizontal padding (16dp), vertical padding (12dp) and a gap (16dp); optional summaries use one line with ellipsis. Expansion exposes Expanded or Collapsed state, and disabled rows retain their enabled contract. Switch rows carry their state on the actionable row. Keep native fields for API keys and other text entry.

After successful model application, Apply model becomes Applied and prevents redundant application while the current draft matches the active configuration. Its disabled Applied state uses the paired secondary-container foreground and background roles for readable confirmation. It exposes “Active for new tasks” as its state description with a polite live region; changing the draft restores Apply model and the “Not applied” state.

### Document and reader headers
Document and extracted-text reader headers expose Edit file and Create note directly when viewing. While editing, the header and More menu offer Text view instead; Save changes remains a direct action where supported. Save as is available through More only. Preview remains a separate format-specific action. PDF More holds Use a tool…, Invert page colors and Recognition method, alongside format-specific actions. Preserve meaningful icon labels and mode-dependent enabled states.

### Search headers
`SearchHeader` initially shows a heading and search action. Search replaces the title in the same native top bar with a single-line `BasicTextField`, using `titleMedium`, the on-surface foreground and primary cursor. Its minimum height is (48dp); the empty hint uses on-surface-variant. Opening requests focus. Close search clears the query and keyboard focus; Clear search removes a nonempty query. Keep search-specific actions distinct from ordinary header actions.

### Notes and speech
Notes uses the shared search header and a native list with a two-line preview, plus Create note and Settings actions. Its full-screen editor uses labeled native title and body fields with Save note, Delete note and, for saved linked notes, Open source document actions. Source metadata can include a page. Unsaved changes trigger a native discard confirmation; source navigation asks the user to save first. Notes retain local source links to a file or recognition task.

`SpeechPlayer` is a compact bottom tonal surface (1dp) with a control row of at least (56dp): Previous sentence, Play/Pause reading, Next sentence, a weighted position slider, a labeled speed action and Speech settings. The slider describes the current sentence and total; unavailable actions are disabled. Errors use a polite live region. Keep sentence position separate from engine transport chunks. Speech settings are a full-screen scrolling native dialog and also a Settings branch, with engine, language, available voice, speed (0.25–3×), Continue to next page and Android speech settings. Voice choices identify Online or On-device where shown; do not imply that every installed engine is offline.

Export as audio is in More and opens a native confirmation/form dialog. Paged text offers Current page and, only when ready, Whole document. The dialog states WAV, speed and language; progress reports speech parts with cancellation and accessible status, then Android's save picker handles the destination. This pattern describes source behavior, not verified voice quality or provider capability.

### Tabs and reading controls
`CompactTabs` uses a native scrollable tab row on the surface color with zero edge padding, preserving selected semantics. `FontStepper` exposes Smaller text and Larger text actions, current-size descriptions and enabled limits; its reading-text range is (12–36), changed in steps of (2). Preserve readable labels and the native control targets.

### Choice cards and notes
`DescribedChoice` uses native clickable cards with radio-button semantics. Selected choices use the primary container, a primary outline (2dp) and a check icon; unselected choices use the surface variant. Internal padding follows the content inset. `InfoNote` pairs the tertiary container with its matching foreground and an information icon. Cards remain meaningful groupings rather than a wrapper around every row.

### Navigation
The native bar/rail presents Tools, Files, Scan, Tasks and Notes with labels and selected icon variants where supplied; Notes uses its sticky-note icon in both states. Main-screen Settings actions open a separate route and return through system Back. Scan is a camera action rather than a selected destination. Tasks includes the running count in its accessible description when present. Keep the same destination behavior across widths.

### Loading and update progress
`LoadingState` combines a compact spinner (24dp, stroke 2dp), a label and a polite live region. Update downloads retain a native linear determinate indicator when total progress is known and an indeterminate indicator otherwise. Compact downloaded/total and ETA labels share a row, with the entire row exposing the full downloaded, total, remaining and ETA summary as available. Do not abbreviate the accessibility summary to match the visual text. Download state remains a polite live message; Cancel download remains available. Release notes render as individually spaced bullet rows with collection and item semantics; the visible bullet is decorative. The resumed, verified-download path claims an installer handoff per work identifier before opening Android’s installer automatically. Preserve the explicit Install update recovery action and Android confirmation. This records the source intent for a once-only automatic handoff, not an observed installer verdict.

### Legal reading pages
The supporting privacy and terms HTML pages inherit the existing light and dark reading palette rather than introducing a new identity. They use system text (17px, line height 1.65), a centered measure capped at (74ch), wrapping navigation links with minimum targets (48px), a skip link, visible link focus and paired selection foreground/background colors for both schemes. Headings establish a plain reading hierarchy; header/footer borders separate navigation and contact information. This is a scoped content-presentation pattern. The reviewed selection-color correction does not establish native UI validation, legal certification or a standalone Pages deployment; public hosting evidence uses verified GitHub Markdown URLs.

## Do's and Don'ts

### Do:
- Do preserve red Material 3 fallback UI accents, effective theme roles and the separate non-red Pagewell launcher mark.
- Do keep at least 48dp interactive targets, system font scaling, safe insets and system Back.
- Do expose labels, selected/toggle state, heading semantics and full progress descriptions.
- Do use compact action panels, native selectors and progressive disclosure for settings.
- Do verify light/dark, phone/tablet and enlarged-font behavior with native captures and accessibility checks.

### Don't:
- Don't trade accessibility for smaller visible controls or icon-only unlabeled actions.
- Don't flatten the near-black theme into indistinguishable surfaces or force fallback red onto wallpaper-derived controls.
- Don't stack action submenus or replace form/confirmation dialogs with action panels.
- Don't claim screenshot review or real TalkBack validation from source inspection alone.

Extraction evidence: the existing theme, compact-control and launcher records are retained. The 0.22 extension was checked against `AppNavigation.kt`, `WorkspaceNavigation.kt`, `HeaderBar.kt`, `CompactControls.kt`, `SwipeTabs.kt`, `NotesScreen.kt`, `SpeechPlayer.kt`, `SpeechExportDialog.kt`, `core/speech` sentence/controller/backend/export source, `SettingsScreen.kt`, `AiOcrSettings.kt`, `RecognitionMethodMenu.kt`, `OcrSupportSettings.kt`, `ReaderScreen.kt`, `DocumentViewerScreen.kt`, `OfficeEditorDialog.kt`, `ViewerScreen.kt`, `ReleaseNotesList.kt`, `ApkUpdateDialog.kt`, `docs/legal.css` and the privacy/terms HTML. This document records source inspection; it does not certify contrast measurements, native screenshot review, real TalkBack behavior, OEM behavior, speech quality or live Gemini/provider accuracy. The separate [0.22 validation record](docs/VALIDATION_0_22_0.md) reports successful CI run 49006053990 at `1e4ccd441fc99d6dfa6540542dc178f534349fa9`: central verification has 257 cases, zero failures/errors and five intentional skips; six native configurations pass all 54 cases and produce 27 captures each. The primary visual pass inspected all six configurations with detailed phone/tablet inspection and found no material visual defect in that bounded pass; the independent native visual review returned SHIP for the scoped UI finish. Those validation results are separate from this source extraction and do not certify physical TalkBack, OEM installation, voice quality or live provider accuracy. See [the earlier 0.21 validation evidence](docs/VALIDATION_0_21_0.md) for its own scope. The HTML/CSS-only design detector does not cover this native Compose app. Sidecar HTML/CSS is an illustrative, self-contained preview of native patterns, not shipped UI or pixel-exact Android rendering.
