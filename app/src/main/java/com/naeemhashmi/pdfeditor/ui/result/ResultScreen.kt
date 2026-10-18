package com.naeemhashmi.pdfeditor.ui.result

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.naeemhashmi.pdfeditor.core.files.FileStore
import com.naeemhashmi.pdfeditor.core.files.OutputFile
import com.naeemhashmi.pdfeditor.ui.JobResult
import com.naeemhashmi.pdfeditor.ui.components.ActionBar
import com.naeemhashmi.pdfeditor.ui.components.InfoNote
import com.naeemhashmi.pdfeditor.ui.components.PrimaryButton
import com.naeemhashmi.pdfeditor.ui.components.SecondaryButton
import com.naeemhashmi.pdfeditor.ui.components.ToolScaffold
import com.naeemhashmi.pdfeditor.ui.toUserMessage
import kotlinx.coroutines.launch

/** "Save as" with the right file type for each output. */
private class SaveAs : ActivityResultContract<OutputFile, Uri?>() {
    override fun createIntent(context: Context, input: OutputFile) = Intent(Intent.ACTION_CREATE_DOCUMENT)
        .addCategory(Intent.CATEGORY_OPENABLE)
        .setType(input.mimeType)
        .putExtra(Intent.EXTRA_TITLE, input.name)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? = intent?.data
}

@Composable
fun ResultScreen(result: JobResult, store: FileStore, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<OutputFile?>(null) }

    val saveOne = rememberLauncherForActivityResult(SaveAs()) { uri ->
        val file = pending ?: return@rememberLauncherForActivityResult
        if (uri != null) scope.launch {
            message = runCatching { store.exportTo(file.file, uri); "Saved ${file.name}" }.getOrElse { it.toUserMessage() }
        }
    }
    val saveAll = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) scope.launch {
            message = runCatching { "Saved ${store.exportAllToTree(result.outputs, uri)} files" }.getOrElse { it.toUserMessage() }
        }
    }

    fun open(output: OutputFile) {
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(store.shareUri(output.file), output.mimeType)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            context.startActivity(Intent.createChooser(intent, "Open ${output.name}"))
        } catch (e: ActivityNotFoundException) {
            message = "No app on this phone can open this file type"
        }
    }

    fun share(outputs: List<OutputFile>) {
        val uris = ArrayList(outputs.map { store.shareUri(it.file) })
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0]).setType(outputs[0].mimeType)
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                .setType(outputs.map { it.mimeType }.distinct().singleOrNull() ?: "*/*")
        }.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, "Share"))
    }

    ToolScaffold(
        title = result.title,
        onBack = onDone,
        message = message,
        onMessageShown = { message = null },
        bottomBar = { ActionBar { PrimaryButton("Back to all tools", onDone) } },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(72.dp))
                    Text(result.title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 8.dp).semantics { heading() })
                    Text(result.summary, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp))
                }
            }
            if (result.outputs.size > 1) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SecondaryButton("Save all to folder", { saveAll.launch(null) }, icon = Icons.Outlined.CreateNewFolder, modifier = Modifier.weight(1f))
                        SecondaryButton("Share all", { share(result.outputs) }, icon = Icons.Outlined.Share, modifier = Modifier.weight(1f))
                    }
                }
            }
            items(result.outputs, key = { it.file.path }) { output ->
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.padding(16.dp)) {
                        Text(output.name, style = MaterialTheme.typography.titleMedium)
                        Text(FileStore.formatSize(output.sizeBytes), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            ResultAction(Icons.AutoMirrored.Outlined.OpenInNew, "Open", "Open ${output.name}") { open(output) }
                            ResultAction(Icons.Outlined.Share, "Share", "Share ${output.name}") { share(listOf(output)) }
                            ResultAction(Icons.Outlined.Download, "Save", "Save ${output.name} to your phone") {
                                pending = output
                                saveOne.launch(output)
                            }
                        }
                    }
                }
            }
            item { InfoNote("Files stay private inside this app until you save or share them. Unsaved results are cleared after a day.") }
        }
    }
}

@Composable
private fun ResultAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, description: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.semantics { contentDescription = description }) {
        Icon(icon, contentDescription = null)
        Text(label, modifier = Modifier.padding(start = 8.dp))
    }
}
