package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import com.example.data.model.SafeActionType
import com.example.data.model.Skill
import com.example.privacy.DataTransfer
import kotlinx.coroutines.launch

@Composable
fun SkillsScreen(
    skills: List<Skill>,
    onToggleSkill: (Skill) -> Unit,
    onSaveSkill: (Skill) -> Unit,
    onDeleteCustomSkill: (Long) -> Unit,
    onImportSkillMarkdown: suspend (String) -> Result<Skill>,
    onExportSkillsMarkdown: suspend () -> String,
    onRunTemplateInChat: (String) -> Unit,
    onRunSaveNote: (String) -> Unit,
    onRunCreateReminder: (String) -> Unit,
    onRunOpenSettings: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editingSkill by remember { mutableStateOf<Skill?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var runningSkill by remember { mutableStateOf<Skill?>(null) }
    val savedNoteMsg = stringResource(R.string.action_saved_note)
    val importOkFmt = stringResource(R.string.skills_import_md_ok)
    val exportOkMsg = stringResource(R.string.skills_export_md_ok)
    val transferErrMsg = stringResource(R.string.memory_transfer_err)

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val text = DataTransfer.readTextFromUri(context, uri).getOrNull()
                if (text == null) {
                    onShowMessage(transferErrMsg)
                } else {
                    onImportSkillMarkdown(text).fold(
                        onSuccess = { imported -> onShowMessage(String.format(importOkFmt, imported.name)) },
                        onFailure = { err -> onShowMessage(err.message ?: transferErrMsg) }
                    )
                }
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val md = onExportSkillsMarkdown()
                val res = DataTransfer.writeTextToUri(context, uri, md)
                onShowMessage(if (res.isSuccess) exportOkMsg else transferErrMsg)
            }
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingSkill = null
                    showEditor = true
                },
                modifier = Modifier.testTag("skills_add_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.skills_add))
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
            Text(
                text = stringResource(R.string.skills_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { importLauncher.launch(arrayOf("text/markdown", "text/plain", "*/*")) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("skills_import_md_btn")
                ) {
                    Icon(Icons.Rounded.FileDownload, contentDescription = null)
                    Text(" " + stringResource(R.string.skills_import_md))
                }
                OutlinedButton(
                    onClick = { exportLauncher.launch("aira_skills.md") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("skills_export_md_btn")
                ) {
                    Icon(Icons.Rounded.FileUpload, contentDescription = null)
                    Text(" " + stringResource(R.string.skills_export_md))
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 80.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(skills, key = { it.id }) { skill ->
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
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = skill.name,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    if (skill.isBuiltIn) {
                                        AssistChip(
                                            onClick = {},
                                            label = { Text(stringResource(R.string.skills_builtin_badge)) }
                                        )
                                    }
                                }
                                Switch(
                                    checked = skill.isEnabled,
                                    onCheckedChange = { onToggleSkill(skill) }
                                )
                            }

                            Text(
                                text = skill.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { runningSkill = skill },
                                    modifier = Modifier.testTag("skill_run_${skill.id}")
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                    Text(" " + stringResource(R.string.skills_run))
                                }

                                Row {
                                    IconButton(onClick = {
                                        editingSkill = skill
                                        showEditor = true
                                    }) {
                                        Icon(
                                            Icons.Rounded.Edit,
                                            contentDescription = stringResource(R.string.skills_edit)
                                        )
                                    }
                                    if (!skill.isBuiltIn) {
                                        IconButton(onClick = { onDeleteCustomSkill(skill.id) }) {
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
                }
            }
        }
    }

    if (showEditor) {
        SkillEditorDialog(
            initial = editingSkill,
            onDismiss = { showEditor = false },
            onSave = { skill ->
                onSaveSkill(skill)
                showEditor = false
            }
        )
    }

    runningSkill?.let { skill ->
        RunSkillConfirmDialog(
            skill = skill,
            onDismiss = { runningSkill = null },
            onConfirm = { param ->
                runningSkill = null
                when (skill.actionType) {
                    SafeActionType.WEB_SEARCH -> {
                        val query = param.ifBlank { skill.name }
                        val url = "https://www.google.com/search?q=" + Uri.encode(query)
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    }
                    SafeActionType.SAVE_NOTE -> {
                        val note = param.ifBlank { skill.instructions }
                        onRunSaveNote(note)
                        onShowMessage(savedNoteMsg)
                    }
                    SafeActionType.CREATE_REMINDER -> {
                        onRunCreateReminder(param.ifBlank { skill.name })
                    }
                    SafeActionType.OPEN_SETTINGS -> onRunOpenSettings()
                    SafeActionType.LIST_REMINDERS -> onRunCreateReminder("")
                    SafeActionType.DIAL_NUMBER -> {
                        val number = param.ifBlank { skill.instructions }
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(number)}")))
                        }
                    }
                    SafeActionType.SET_CLOCK_ALARM -> onRunCreateReminder(param.ifBlank { skill.name })
                    SafeActionType.SHARE_TEXT -> {
                        val text = param.ifBlank { skill.instructions }
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, text)
                        }
                        runCatching { context.startActivity(Intent.createChooser(intent, skill.name)) }
                    }
                    null -> onRunTemplateInChat(param.ifBlank { skill.instructions })
                    else -> onRunTemplateInChat(param.ifBlank { skill.instructions })
                }
            }
        )
    }
}

@Composable
private fun RunSkillConfirmDialog(
    skill: Skill,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val needsInput = skill.actionType in setOf(
        SafeActionType.WEB_SEARCH,
        SafeActionType.SAVE_NOTE,
        SafeActionType.CREATE_REMINDER,
        SafeActionType.DIAL_NUMBER,
        SafeActionType.SHARE_TEXT
    )
    var param by remember(skill) { mutableStateOf("") }

    val confirmDescription = when (skill.actionType) {
        SafeActionType.WEB_SEARCH -> stringResource(R.string.action_confirm_web)
        SafeActionType.SAVE_NOTE -> stringResource(R.string.action_confirm_save_note)
        SafeActionType.CREATE_REMINDER -> stringResource(R.string.action_confirm_reminder)
        SafeActionType.OPEN_SETTINGS -> stringResource(R.string.action_confirm_settings)
        SafeActionType.DIAL_NUMBER -> stringResource(R.string.action_confirm_dial)
        SafeActionType.SET_CLOCK_ALARM -> stringResource(R.string.action_confirm_clock_alarm)
        SafeActionType.SHARE_TEXT -> stringResource(R.string.action_confirm_share)
        else -> skill.instructions
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.skills_run_confirm_title) + " · " + skill.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = confirmDescription,
                    style = MaterialTheme.typography.bodyMedium
                )
                if (needsInput) {
                    OutlinedTextField(
                        value = param,
                        onValueChange = { param = it },
                        placeholder = { Text(stringResource(R.string.skills_param_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !needsInput || param.isNotBlank(),
                onClick = { onConfirm(param.trim()) }
            ) {
                Text(stringResource(R.string.action_confirm_btn))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.perm_cancel))
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SkillEditorDialog(
    initial: Skill?,
    onDismiss: () -> Unit,
    onSave: (Skill) -> Unit
) {
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var desc by remember(initial) { mutableStateOf(initial?.description.orEmpty()) }
    var instructions by remember(initial) { mutableStateOf(initial?.instructions.orEmpty()) }
    var actionType by remember(initial) { mutableStateOf(initial?.actionType) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.skills_add else R.string.skills_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.skills_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text(stringResource(R.string.skills_desc_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = instructions,
                    onValueChange = { instructions = it },
                    label = { Text(stringResource(R.string.skills_prompt_label)) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = stringResource(R.string.skills_action_type),
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = actionType == null,
                        onClick = { actionType = null },
                        label = { Text(stringResource(R.string.skills_action_none)) }
                    )
                    FilterChip(
                        selected = actionType == SafeActionType.WEB_SEARCH,
                        onClick = { actionType = SafeActionType.WEB_SEARCH },
                        label = { Text(stringResource(R.string.action_web_search)) }
                    )
                    FilterChip(
                        selected = actionType == SafeActionType.SAVE_NOTE,
                        onClick = { actionType = SafeActionType.SAVE_NOTE },
                        label = { Text(stringResource(R.string.action_save_note)) }
                    )
                    FilterChip(
                        selected = actionType == SafeActionType.CREATE_REMINDER,
                        onClick = { actionType = SafeActionType.CREATE_REMINDER },
                        label = { Text(stringResource(R.string.action_create_reminder)) }
                    )
                    FilterChip(
                        selected = actionType == SafeActionType.OPEN_SETTINGS,
                        onClick = { actionType = SafeActionType.OPEN_SETTINGS },
                        label = { Text(stringResource(R.string.action_open_settings)) }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && instructions.isNotBlank(),
                onClick = {
                    onSave(
                        (initial ?: Skill(name = "", description = "", instructions = "")).copy(
                            name = name.trim(),
                            description = desc.trim().ifBlank { name.trim() },
                            instructions = instructions.trim(),
                            actionType = actionType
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
