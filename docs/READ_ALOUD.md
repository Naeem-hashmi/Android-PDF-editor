# Read aloud and notes

Open a text/Office document, or recognize a PDF's text. The compact player sits at the bottom of the reading screen, below page navigation when the format has pages. It reads document text, not the app's controls. Editing pauses playback.

- Previous/next move by sentence; Play/Pause retains the latest position the engine reports. The slider seeks sentences and has a spoken sentence-position label.
- Speed opens a rate slider. Speech settings selects a real installed Android engine, language and voice; choices come from that engine, not a built-in catalogue. Install voice data through Android speech settings when necessary. On-device and online voices follow their engine's capabilities and policies.
- Continue to next page is off by default. When enabled, reading advances through saved text, skips confirmed empty PDF pages and stops with a clear message if the next page is not ready. Non-paged files are read as one continuous text document.
- Text is split into sentences and bounded engine chunks. A long sentence is completed across chunks before advancing. Playback releases its engine connection when you navigate away; it is not an audiobook background service.
- More → Export as audio creates WAV audio using the selected voice and speed. Paged documents offer Current page and, after all pages are ready, Whole document. Non-paged files export their text. Synthesis has progress, cancellation and timeout/error handling. Android's save picker chooses the destination. Export is a foreground operation; leaving the screen cancels unfinished work. The selected engine must support file synthesis and compatible PCM output. No speech model is bundled with Pagewell.

Create note in a reading header opens a private note with its source link. Notes in the main navigation supports full-text search, editing and deletion. Open source document returns to the recognized PDF page when the task remains available. Deleting a note keeps its source document. Removing a source/task does not remove notes; a missing source reports that it is no longer available. Notes are excluded from Android backup under Pagewell's current policy.
