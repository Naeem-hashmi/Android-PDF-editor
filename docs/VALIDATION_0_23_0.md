# Pagewell 0.23.0 validation

The final focused local run passed 49 tests across nine suites, with zero skips, errors or failures. Android lint and Android test APK assembly passed. The suites exercise speech recovery, reading controls, per-file positions, PDF navigation, selected task deletion, worker cleanup, native document semantics and HTML and Office parsing.

An earlier full local run had five failures in tests looking for visible Previous and Next labels after those actions became icon buttons. The corrected tests use accessibility descriptions and retain navigation and boundary assertions. The subsequent 47-case run passed. These overlapping focused runs should not be added together.

The website checks passed 32 route and viewport combinations. The metadata tests passed three cases. The Play listing and native runner checks passed. See [website evidence](../web-tests/PAGEWELL_SITE.md).

## Speech limits

The reported MS Voice interruption has no engine trace. A timeout alone cannot identify a language mismatch, a busy service or a network delay. Android's [TextToSpeechService](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/java/android/speech/tts/TextToSpeechService.java) queues file synthesis per caller, though engines can share synthesis capacity. Pagewell retries interrupted chunks using its own connection. Tests simulate stop, missing callbacks, cancellation and recovery. A physical test with MS Voice and TalkBack remains necessary to assess that combination.

To reproduce, select MS Voice, test the chosen language and rate, then export mixed Urdu and English with TalkBack active. Check that the percentage advances, Retry keeps completed audio in the open dialog, the saved WAV plays to the end and cancellation removes temporary audio. Check a second installed voice separately. Some voices do not support file synthesis.

Native tables preserve cell text and span metadata. Large virtualized tables may show separate row borders across merged cells. Exact Microsoft Word pagination is outside this check.
