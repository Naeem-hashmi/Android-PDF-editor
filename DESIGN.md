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

This is a code-led record of the incumbent system and the approved compact refinement, not a new visual world or an approved visual comp. The direction is recorded in [the compact UX plan](docs/COMPACT_UX_PLAN.md) and [the 0.21 refinement plan](docs/REFINEMENT_0_21_PLAN.md). No PRODUCT.md was present at extraction. The launcher uses generated interlocking document ribbons with a separate cursor, replacing the book/red mark; its generated origin, packaging and transparent monochrome alpha mask are recorded in [logo provenance](docs/LOGO_PROVENANCE.md).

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

Settings use a full-width scrolling column with content insets from the frontmatter. Rows carry a leading icon, text, optional short summary and trailing disclosure or state. The section stack is Settings → Text recognition (OCR) → AI OCR → AI model setup; Offline OCR (Tesseract) is a sibling branch for language and quality. AI OCR also links to local OCR diagnostics. Model discovery/search is a child view of setup with an Available models header; Back returns to setup before moving up the settings stack. Setup holds provider/key controls, selected model, Test OCR and Apply model. Advanced settings reveal batch size, image quality, recovery and usage. Testing uses the selected pages-per-request count, and applying requires a successful test. Keep discovery separate from testing and application.

At screen widths below (600dp), primary destinations use a bottom navigation bar. At (600dp) and wider, the same destinations use a navigation rail. Scan remains a direct action, and Tasks can display the active-work count. The outer scaffold reserves navigation space; individual screens handle their own status-bar insets.

Source/type, task-status and OCR-result filters use scrollable tabs below the relevant header. Keep labels single-line and permit horizontal scrolling rather than squeezing all choices into the width. File and task content also accepts horizontal swipes, with explicit Next tab and Previous tab accessibility actions; the gesture changes one tab after a drag exceeding (64dp), without wrapping. Files retain directory stacks and folder context per source tab; entering a directory stays in that tab. Use safe drawing insets, IME accommodation and scrolling for available space. The native screenshots and font-scaling matrix are validation evidence to collect, not a reason to hard-code device sizes.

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
`SettingSelect` keeps a read-only Material outlined field, `ExposedDropdownMenuBox`, a leading icon and a native noneditable `menuAnchor`. Opening it presents the shared focusable compact `ActionDialog` popup rather than an inner `ExposedDropdownMenu`. The trailing arrow has a (48dp) anchor region; the popup places its labeled close X over that region. Native `DropdownMenuItem` choice rows expose radio-button role and selected state. The popup provides the accessible full-window outside-close target and an explicit Close menu row. `SettingActionRow` is a full-row button with an optional summary and expanded/collapsed description. Switch rows carry their state on the actionable row. Keep native fields for API keys and other text entry.

After successful model application, Apply model becomes Applied and prevents redundant application while the current draft matches the active configuration. Its disabled Applied state uses the paired secondary-container foreground and background roles for readable confirmation. It exposes “Active for new tasks” as its state description with a polite live region; changing the draft restores Apply model and the “Not applied” state.

### Document and reader headers
Document and extracted-text reader headers expose Edit file directly when viewing. While editing, the header and More menu offer Text view instead; Save and Save as remain available where supported. Preview remains a separate format-specific action. Preserve meaningful icon labels and mode-dependent enabled states.

### Tabs and reading controls
`CompactTabs` uses a native scrollable tab row on the surface color with zero edge padding, preserving selected semantics. `FontStepper` exposes Smaller text and Larger text actions, current-size descriptions and enabled limits; its reading-text range is (12–36), changed in steps of (2). Preserve readable labels and the native control targets.

### Choice cards and notes
`DescribedChoice` uses native clickable cards with radio-button semantics. Selected choices use the primary container, a primary outline (2dp) and a check icon; unselected choices use the surface variant. Internal padding follows the content inset. `InfoNote` pairs the tertiary container with its matching foreground and an information icon. Cards remain meaningful groupings rather than a wrapper around every row.

### Navigation
The native bar/rail presents labeled destinations and selected icon variants. Scan is a camera action rather than a selected destination. Tasks includes the running count in its accessible description when present. Keep the same destination behavior across widths.

### Loading and update progress
`LoadingState` combines a compact spinner (24dp, stroke 2dp), a label and a polite live region. Update downloads retain a native linear determinate indicator when total progress is known and an indeterminate indicator otherwise. Compact downloaded/total and ETA labels share a row, with the entire row exposing the full downloaded, total, remaining and ETA summary as available. Do not abbreviate the accessibility summary to match the visual text. Download state remains a polite live message; Cancel download remains available. Update confirmation and installation are native dialog/system flows.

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

Extraction evidence: `Theme.kt`, `Components.kt`, `CompactControls.kt`, `AddPages.kt`, `MenuOrigin.kt`, `MenuItem.kt`, `ItemActions.kt`, `SwipeTabs.kt`, `AppNavigation.kt`, `SettingsScreen.kt`, `AiOcrSettings.kt`, `OcrSupportSettings.kt`, `DocumentViewerScreen.kt`, `ReaderScreen.kt`, `FilesScreen.kt`, resource `colors.xml`, and `ApkUpdateDialog.kt`, plus the direction and logo records linked above. This document records source inspection; it does not certify contrast measurements, screenshot review, real TalkBack behavior or OEM behavior. This source extraction does not establish native validation results; see [the evolving 0.21 validation evidence](docs/VALIDATION_0_21_0.md) for build, test and native capture status. No physical TalkBack or live Gemini/provider validation is claimed. The HTML/CSS-only design detector does not cover this native Compose app. Sidecar HTML/CSS is an illustrative, self-contained preview of native patterns, not shipped UI or pixel-exact Android rendering.
