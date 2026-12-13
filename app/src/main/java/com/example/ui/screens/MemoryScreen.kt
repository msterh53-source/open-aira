package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.MemoryItem
import com.example.privacy.DataTransfer
import kotlinx.coroutines.launch

@Composable
fun MemoryScreen(
    memories: List<MemoryItem>,
    onSaveMemory: (MemoryItem) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onClearAllMemories: () -> Unit,
    onBuildExportJson: suspend () -> String,
    onImportJson: suspend (String) -> Int,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var searchQuery by remember { mutableStateOf("") }
    var editingItem by remember { mutableStateOf<MemoryItem?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var clearConfirmStep by remember { mutableStateOf(0) }

    val exportOkMsg = stringResource(R.string.memory_export_ok)
    val transferErrMsg = stringResource(R.string.memory_transfer_err)

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = onBuildExportJson()
                val res = DataTransfer.writeTextToUri(context, uri, json)
                onShowMessage(if (res.isSuccess) exportOkMsg else transferErrMsg)
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val read = DataTransfer.readTextFromUri(context, uri)
                read.onSuccess { text ->
                    val count = runCatching { onImportJson(text) }.getOrElse { -1 }
                    if (count >= 0) {
                        onShowMessage(context.getString(R.string.memory_import_ok, count))
                    } else {
                        onShowMessage(transferErrMsg)
                    }
                }.onFailure {
                    onShowMessage(transferErrMsg)
                }
            }
        }
    }

    val filtered = remember(memories, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) memories
        else memories.filter {
            it.title.lowercase().contains(q) ||
                it.content.lowercase().contains(q) ||
                it.category.lowercase().contains(q)
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingItem = null
                    showEditor = true
                },
                modifier = Modifier.testTag("memory_add_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.memory_add))
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(stringResource(R.string.memory_search_hint)) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .testTag("memory_search_input"),
                shape = MaterialTheme.shapes.medium
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { exportLauncher.launch("jarvis_memories.json") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("memory_export_btn")
                ) {
                    Icon(Icons.Rounded.FileUpload, contentDescription = null)
                    Text(" " + stringResource(R.string.memory_export))
                }
                OutlinedButton(
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("memory_import_btn")
                ) {
                    Icon(Icons.Rounded.FileDownload, contentDescription = null)
                    Text(" " + stringResource(R.string.memory_import))
                }
                if (memories.isNotEmpty()) {
                    IconButton(
                        onClick = { clearConfirmStep = 1 },
                        modifier = Modifier.testTag("memory_clear_all_btn")
                    ) {
                        Icon(
                            Icons.Rounded.DeleteSweep,
                            contentDescription = stringResource(R.string.memory_clear_all),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Psychology,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(R.string.memory_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 80.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.id }) { item ->
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer
                            ),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AssistChip(
                                        onClick = {},
                                        label = { Text(item.category) }
                                    )
                                    Row {
                                        IconButton(onClick = {
                                            editingItem = item
                                            showEditor = true
                                        }) {
                                            Icon(
                                                Icons.Rounded.Edit,
                                                contentDescription = stringResource(R.string.memory_edit)
                                            )
                                        }
                                        IconButton(onClick = { onDeleteMemory(item.id) }) {
                                            Icon(
                                                Icons.Rounded.Delete,
                                                contentDescription = stringResource(R.string.memory_delete),
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = item.content,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        MemoryEditorDialog(
            initial = editingItem,
            onDismiss = { showEditor = false },
            onSave = { item ->
                onSaveMemory(item)
                showEditor = false
            }
        )
    }

    if (clearConfirmStep == 1) {
        AlertDialog(
            onDismissRequest = { clearConfirmStep = 0 },
            title = { Text(stringResource(R.string.memory_clear_confirm_1_title)) },
            text = { Text(stringResource(R.string.memory_clear_confirm_1_body)) },
            confirmButton = {
                Button(onClick = { clearConfirmStep = 2 }) {
                    Text(stringResource(R.string.perm_allow))
                }
            },
            dismissButton = {
                TextButton(onClick = { clearConfirmStep = 0 }) {
                    Text(stringResource(R.string.perm_cancel))
                }
            }
        )
    } else if (clearConfirmStep == 2) {
        AlertDialog(
            onDismissRequest = { clearConfirmStep = 0 },
            title = { Text(stringResource(R.string.memory_clear_confirm_2_title)) },
            text = { Text(stringResource(R.string.memory_clear_confirm_2_body)) },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        onClearAllMemories()
                        clearConfirmStep = 0
                    }
                ) {
                    Text(stringResource(R.string.memory_clear_all))
                }
            },
            dismissButton = {
                TextButton(onClick = { clearConfirmStep = 0 }) {
                    Text(stringResource(R.string.perm_cancel))
                }
            }
        )
    }
}

@Composable
private fun MemoryEditorDialog(
    initial: MemoryItem?,
    onDismiss: () -> Unit,
    onSave: (MemoryItem) -> Unit
) {
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var content by remember { mutableStateOf(initial?.content.orEmpty()) }
    var category by remember { mutableStateOf(initial?.category ?: "General") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(if (initial == null) R.string.memory_add else R.string.memory_edit)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.memory_key_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text(stringResource(R.string.memory_category_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text(stringResource(R.string.memory_value_label)) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank() && content.isNotBlank(),
                onClick = {
                    onSave(
                        (initial ?: MemoryItem(title = "", content = "")).copy(
                            title = title.trim(),
                            content = content.trim(),
                            category = category.trim().ifBlank { "General" }
                        )
                    )
                }
            ) {
                Text(stringResource(R.string.memory_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.perm_cancel))
            }
        }
    )
}
