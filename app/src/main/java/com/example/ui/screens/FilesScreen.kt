package com.example.ui.screens

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.model.GeneratedImageFile
import com.example.data.model.SafeFolderItem
import com.example.data.model.WorkspaceFileItem
import com.example.files.SafeFileManager
import com.example.reminders.ReminderTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun FilesScreen(
    folders: List<SafeFolderItem>,
    safeFileManager: SafeFileManager,
    onPinFolderUri: (Uri) -> Unit,
    onUnpinFolder: (SafeFolderItem) -> Unit,
    onAskAiraAboutFile: (fileName: String, content: String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) }
    var activeFolder by remember { mutableStateOf<SafeFolderItem?>(null) }
    val dirStack = remember { mutableStateListOf<Pair<String, String>>() }
    var entries by remember { mutableStateOf<List<WorkspaceFileItem>>(emptyList()) }
    var isLoadingEntries by remember { mutableStateOf(false) }
    var accessLost by remember { mutableStateOf(false) }

    var previewItem by remember { mutableStateOf<WorkspaceFileItem?>(null) }
    var previewText by remember { mutableStateOf<String?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<WorkspaceFileItem?>(null) }
    var deleteTarget by remember { mutableStateOf<WorkspaceFileItem?>(null) }

    var generatedImages by remember { mutableStateOf<List<GeneratedImageFile>>(emptyList()) }
    var deleteImageTarget by remember { mutableStateOf<GeneratedImageFile?>(null) }

    val createdMsg = stringResource(R.string.files_created_ok)
    val renamedMsg = stringResource(R.string.files_renamed_ok)
    val deletedMsg = stringResource(R.string.files_deleted_ok)
    val opFailedMsg = stringResource(R.string.files_op_failed)

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            onPinFolderUri(uri)
        }
    }

    val loadCurrentDirectory: () -> Unit = {
        val folder = activeFolder
        if (folder == null) {
            entries = emptyList()
            accessLost = false
        } else {
            val treeUri = Uri.parse(folder.treeUri)
            val currentDocUri = dirStack.lastOrNull()?.first?.let { Uri.parse(it) }
                ?: runCatching { safeFileManager.rootDocumentUri(treeUri) }.getOrNull()
            if (currentDocUri == null) {
                entries = emptyList()
                accessLost = true
            } else {
                scope.launch {
                    isLoadingEntries = true
                    safeFileManager.listChildren(currentDocUri, treeUri)
                        .onSuccess {
                            accessLost = false
                            entries = it
                        }
                        .onFailure { err ->
                            entries = emptyList()
                            if (err is SecurityException || !safeFileManager.hasPersistedAccess(folder.treeUri)) {
                                accessLost = true
                            } else {
                                accessLost = false
                                onShowMessage(err.message ?: opFailedMsg)
                            }
                        }
                    isLoadingEntries = false
                }
            }
        }
    }

    LaunchedEffect(folders) {
        val current = activeFolder
        if (current == null || folders.none { it.id == current.id }) {
            activeFolder = folders.firstOrNull()
            dirStack.clear()
        }
    }

    LaunchedEffect(activeFolder, dirStack.size) {
        loadCurrentDirectory()
    }

    LaunchedEffect(selectedTab) {
        if (selectedTab == 1) {
            generatedImages = safeFileManager.listGeneratedImages()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PrimaryTabRow(
            selectedTabIndex = selectedTab,
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth()
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text(stringResource(R.string.files_tab_folders)) },
                modifier = Modifier.testTag("files_tab_folders")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text(stringResource(R.string.files_tab_images)) },
                modifier = Modifier.testTag("files_tab_images")
            )
        }

        if (selectedTab == 0) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 720.dp)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                        ),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Text(
                            text = stringResource(R.string.files_saf_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                item {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                runCatching { folderPicker.launch(null) }
                                    .onFailure { onShowMessage(opFailedMsg) }
                            },
                            modifier = Modifier.testTag("files_pin_folder_btn")
                        ) {
                            Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("  " + stringResource(R.string.files_pin_folder))
                        }
                        folders.forEach { folder ->
                            val isSelected = activeFolder?.id == folder.id
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    activeFolder = folder
                                    dirStack.clear()
                                },
                                label = { Text(folder.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { onUnpinFolder(folder) },
                                        modifier = Modifier.size(20.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Delete,
                                            contentDescription = stringResource(R.string.files_unpin_folder),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            )
                        }
                    }
                }

                if (folders.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = stringResource(R.string.files_empty_folders),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else if (activeFolder != null) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                if (dirStack.isNotEmpty()) {
                                    IconButton(
                                        onClick = { dirStack.removeAt(dirStack.lastIndex) },
                                        modifier = Modifier.testTag("files_up_dir_btn")
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.ArrowBack,
                                            contentDescription = stringResource(R.string.files_up_dir)
                                        )
                                    }
                                }
                                val selectedFolder = activeFolder
                                Text(
                                    text = buildString {
                                        append(selectedFolder?.displayName.orEmpty())
                                        dirStack.forEach { append(" / ${it.second}") }
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(
                                    onClick = { loadCurrentDirectory() },
                                    modifier = Modifier.testTag("files_refresh_btn")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.files_refresh))
                                }
                                if (!accessLost) {
                                    OutlinedButton(
                                        onClick = { showCreateDialog = true },
                                        modifier = Modifier.testTag("files_new_file_btn")
                                    ) {
                                        Icon(Icons.Rounded.NoteAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Text(" " + stringResource(R.string.files_new_file))
                                    }
                                }
                            }
                        }
                    }

                    if (accessLost) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = stringResource(R.string.files_access_lost),
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    } else if (isLoadingEntries) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                    } else if (entries.isEmpty()) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = stringResource(R.string.files_folder_empty),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        }
                    } else {
                        items(entries, key = { it.documentUri }) { item ->
                            WorkspaceFileRow(
                                item = item,
                                onOpen = {
                                    if (item.isDirectory) {
                                        dirStack.add(item.documentUri to item.name)
                                    } else {
                                        previewItem = item
                                        previewText = null
                                        if (SafeFileManager.isReadableTextFile(item.name, item.mimeType)) {
                                            scope.launch {
                                                safeFileManager.readTextDocument(Uri.parse(item.documentUri))
                                                    .onSuccess { previewText = it }
                                                    .onFailure { onShowMessage(it.message ?: opFailedMsg) }
                                            }
                                        }
                                    }
                                },
                                onRename = { renameTarget = item },
                                onDelete = { deleteTarget = item }
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 720.dp)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (generatedImages.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Image, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = stringResource(R.string.files_images_empty),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(generatedImages, key = { it.filePath }) { img ->
                        GeneratedImageCard(
                            imageFile = img,
                            onShare = {
                                runCatching {
                                    val file = File(img.filePath)
                                    val uri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        file
                                    )
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "image/png"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, img.name))
                                }.onFailure {
                                    onShowMessage(it.message ?: opFailedMsg)
                                }
                            },
                            onDelete = { deleteImageTarget = img }
                        )
                    }
                }
            }
        }
    }

    // Create text file dialog
    if (showCreateDialog && activeFolder != null) {
        CreateTextFileDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name, body ->
                val folder = activeFolder ?: return@CreateTextFileDialog
                val treeUri = Uri.parse(folder.treeUri)
                val parentDocUri = dirStack.lastOrNull()?.first?.let { Uri.parse(it) }
                    ?: safeFileManager.rootDocumentUri(treeUri)
                scope.launch {
                    safeFileManager.createTextDocument(parentDocUri, name, body)
                        .onSuccess {
                            showCreateDialog = false
                            onShowMessage(createdMsg)
                            loadCurrentDirectory()
                        }
                        .onFailure {
                            onShowMessage(it.message ?: opFailedMsg)
                        }
                }
            }
        )
    }

    // Preview text / file dialog
    val activePreview = previewItem
    if (activePreview != null) {
        val isText = SafeFileManager.isReadableTextFile(activePreview.name, activePreview.mimeType)
        AlertDialog(
            onDismissRequest = {
                previewItem = null
                previewText = null
            },
            title = { Text(activePreview.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${activePreview.mimeType} • ${SafeFileManager.formatFileSize(activePreview.sizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!isText) {
                        Text(
                            text = stringResource(R.string.files_preview_unsupported, activePreview.mimeType),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    } else if (previewText == null) {
                        CircularProgressIndicator()
                    } else {
                        Text(
                            text = previewText.orEmpty().ifBlank { "(empty file)" },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                if (isText && previewText != null) {
                    Button(
                        onClick = {
                            val name = activePreview.name
                            val body = previewText.orEmpty()
                            previewItem = null
                            previewText = null
                            onAskAiraAboutFile(name, body)
                        },
                        modifier = Modifier.testTag("files_ask_aira_btn")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(" " + stringResource(R.string.files_ask_aira))
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        previewItem = null
                        previewText = null
                    }
                ) {
                    Text(stringResource(R.string.perm_cancel))
                }
            }
        )
    }

    // Rename dialog
    val renameItem = renameTarget
    if (renameItem != null) {
        var newName by remember(renameItem) { mutableStateOf(renameItem.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(stringResource(R.string.files_rename_title)) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = newName.isNotBlank() && newName.trim() != renameItem.name,
                    onClick = {
                        scope.launch {
                            safeFileManager.renameDocument(Uri.parse(renameItem.documentUri), newName)
                                .onSuccess {
                                    renameTarget = null
                                    onShowMessage(renamedMsg)
                                    loadCurrentDirectory()
                                }
                                .onFailure { onShowMessage(it.message ?: opFailedMsg) }
                        }
                    }
                ) {
                    Text(stringResource(R.string.files_rename_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(stringResource(R.string.perm_cancel))
                }
            }
        )
    }

    // Delete SAF file confirmation
    val deleting = deleteTarget
    if (deleting != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.files_delete_confirm_title)) },
            text = { Text(stringResource(R.string.files_delete_confirm_body, deleting.name)) },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        scope.launch {
                            safeFileManager.deleteDocument(Uri.parse(deleting.documentUri))
                                .onSuccess { ok ->
                                    deleteTarget = null
                                    if (ok) {
                                        onShowMessage(deletedMsg)
                                        loadCurrentDirectory()
                                    } else {
                                        onShowMessage(opFailedMsg)
                                    }
                                }
                                .onFailure { onShowMessage(it.message ?: opFailedMsg) }
                        }
                    }
                ) {
                    Text(stringResource(R.string.memory_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.perm_cancel))
                }
            }
        )
    }

    // Delete generated image confirmation
    val delImg = deleteImageTarget
    if (delImg != null) {
        AlertDialog(
            onDismissRequest = { deleteImageTarget = null },
            title = { Text(stringResource(R.string.files_delete_confirm_title)) },
            text = { Text(stringResource(R.string.files_delete_confirm_body, delImg.name)) },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        scope.launch {
                            val ok = safeFileManager.deleteGeneratedImage(delImg.filePath)
                            deleteImageTarget = null
                            if (ok) {
                                onShowMessage(deletedMsg)
                                generatedImages = safeFileManager.listGeneratedImages()
                            } else {
                                onShowMessage(opFailedMsg)
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.memory_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteImageTarget = null }) {
                    Text(stringResource(R.string.perm_cancel))
                }
            }
        )
    }
}

@Composable
private fun WorkspaceFileRow(
    item: WorkspaceFileItem,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (item.isDirectory) Icons.Rounded.Folder else Icons.Rounded.Description,
                contentDescription = null,
                tint = if (item.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = buildString {
                    if (!item.isDirectory) {
                        append(SafeFileManager.formatFileSize(item.sizeBytes))
                    } else {
                        append("Folder")
                    }
                    if (item.lastModifiedMillis > 0L) {
                        append(" • ${ReminderTime.formatDateTime(item.lastModifiedMillis)}")
                    }
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onRename) {
                Icon(
                    Icons.Rounded.DriveFileRenameOutline,
                    contentDescription = stringResource(R.string.files_rename_title)
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = stringResource(R.string.memory_delete),
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun GeneratedImageCard(
    imageFile: GeneratedImageFile,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    var bmp by remember(imageFile.filePath) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(imageFile.filePath) {
        bmp = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(imageFile.filePath) }.getOrNull()
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            bmp?.let { bitmap ->
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = imageFile.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(MaterialTheme.shapes.medium)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = imageFile.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${SafeFileManager.formatFileSize(imageFile.sizeBytes)} • ${ReminderTime.formatDateTime(imageFile.lastModifiedMillis)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row {
                    IconButton(onClick = onShare) {
                        Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.chat_share_image))
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = stringResource(R.string.memory_delete),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateTextFileDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, content: String) -> Unit
) {
    var fileName by remember { mutableStateOf("aira_note.txt") }
    var fileContent by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.files_new_file)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text(stringResource(R.string.files_file_name_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("files_create_name_input")
                )
                OutlinedTextField(
                    value = fileContent,
                    onValueChange = { fileContent = it },
                    label = { Text(stringResource(R.string.files_file_content_label)) },
                    minLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("files_create_body_input")
                )
            }
        },
        confirmButton = {
            Button(
                enabled = fileName.isNotBlank(),
                onClick = { onCreate(fileName.trim(), fileContent) },
                modifier = Modifier.testTag("files_create_confirm_btn")
            ) {
                Text(stringResource(R.string.files_create_btn))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.perm_cancel))
            }
        }
    )
}
