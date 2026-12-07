package com.naeemhashmi.pdfeditor.ui.common

/** Invert rasterized pages so scanned content receives the same low-light treatment as digital text. */
internal fun pageInversionMatrix(): FloatArray = floatArrayOf(
    -1f, 0f, 0f, 0f, 255f,
    0f, -1f, 0f, 0f, 255f,
    0f, 0f, -1f, 0f, 255f,
    0f, 0f, 0f, 1f, 0f,
)
