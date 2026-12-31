package io.github.daveskura.davefiles.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.daveskura.davefiles.ConflictPolicy
import io.github.daveskura.davefiles.ExplorerViewModel
import io.github.daveskura.davefiles.FileEntry
import io.github.daveskura.davefiles.FileOps
import io.github.daveskura.davefiles.Operation
import java.io.File

/** Asks for a name; like Windows, only the part before the extension starts out selected. */
@Composable
fun NameDialog(title: String, initial: String, isFile: Boolean, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val stemLength = initial.lastIndexOf('.').takeIf { isFile && it > 0 } ?: initial.length
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, stemLength))) }
    val name = value.text.trim()
    val error = FileOps.nameError(name)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val submit = {
        if (error == null) {
            onDismiss()
            onConfirm(name)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value, { value = it },
                Modifier.fillMaxWidth().focusRequester(focus),
                singleLine = true,
                isError = error != null && name.isNotEmpty(),
                supportingText = if (error != null && name.isNotEmpty()) ({ Text(error) }) else null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
            )
        },
        confirmButton = { TextButton(submit, enabled = error == null) { Text("OK") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun DeleteDialog(files: List<File>, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val what = if (files.size == 1) "\"${files[0].name}\"" else "these ${files.size} items"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete permanently?") },
        text = { Text("Delete $what? There is no Recycle Bin, so this can't be undone.") },
        confirmButton = {
            TextButton({ onDismiss(); onConfirm() }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun ConflictDialog(names: List<String>, onChoice: (ConflictPolicy?) -> Unit) {
    AlertDialog(
        onDismissRequest = { onChoice(null) },
        title = { Text("Replace or skip files") },
        text = {
            val list = names.take(4).joinToString("\n") + if (names.size > 4) "\nand ${names.size - 4} more" else ""
            Text("The destination already has:\n\n$list\n\nFolders with the same name are merged, unless you keep both.")
        },
        confirmButton = {
            Column {
                TextButton({ onChoice(ConflictPolicy.REPLACE) }) { Text("Replace files") }
                TextButton({ onChoice(ConflictPolicy.SKIP) }) { Text("Skip these files") }
                TextButton({ onChoice(ConflictPolicy.KEEP_BOTH) }) { Text("Keep both") }
                TextButton({ onChoice(null) }) { Text("Cancel") }
            }
        },
    )
}

@Composable
fun ProgressDialog(operation: Operation, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text(operation.title + "…") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(operation.item, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                if (operation.total > 0) {
                    LinearProgressIndicator(
                        progress = { (operation.done.toFloat() / operation.total).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("${FileOps.formatSize(operation.done)} of ${FileOps.formatSize(operation.total)}")
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = { TextButton(onCancel) { Text("Cancel") } },
    )
}

@Composable
fun PropertiesDialog(files: List<File>, viewModel: ExplorerViewModel, onDismiss: () -> Unit) {
    val totals by produceState<FileOps.Totals?>(null, files) { value = viewModel.totals(files) }
    val single = files.singleOrNull()?.let { remember(it) { FileEntry.of(it) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(single?.name ?: ExplorerViewModel.countLabel(files.size), maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (single != null) Property("Type", single.typeName)
                Property("Location", files[0].parent.orEmpty())
                val t = totals
                Property("Size", if (t == null) "Calculating…" else "${FileOps.formatSize(t.bytes)} (${"%,d".format(t.bytes)} bytes)")
                if (single == null || single.isDirectory) {
                    // The folder being inspected isn't one of its own contents.
                    val folders = t?.let { if (single != null) it.folders - 1 else it.folders }
                    Property("Contains", if (t == null) "Calculating…" else "${t.files} files, $folders folders")
                }
                if (single != null) Property("Modified", formatDate(single.modified))
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Close") } },
    )
}

@Composable
private fun Property(label: String, value: String) {
    Row {
        Text(label, Modifier.width(84.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value)
    }
}
