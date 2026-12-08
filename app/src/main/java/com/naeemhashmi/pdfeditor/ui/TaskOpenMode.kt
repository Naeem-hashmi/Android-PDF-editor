package com.naeemhashmi.pdfeditor.ui

import com.naeemhashmi.pdfeditor.core.tasks.*

internal enum class TaskOpenMode { READER, OUTPUT, DETAILS }
internal fun taskOpenMode(task: TaskRecord?): TaskOpenMode = when {
    task?.spec is ExtractTextSpec -> TaskOpenMode.READER
    task?.status == TaskStatus.DONE && task.outputs.size == 1 -> TaskOpenMode.OUTPUT
    else -> TaskOpenMode.DETAILS
}
