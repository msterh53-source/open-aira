package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.automation.TaskScheduleHelper
import com.example.data.model.AppLanguage
import com.example.data.model.BackgroundTaskItem
import com.example.data.model.BackgroundTaskType
import com.example.reminders.ReminderTime

@Composable
fun AutomationsScreen(
    tasks: List<BackgroundTaskItem>,
    language: AppLanguage,
    onSaveTask: (BackgroundTaskItem) -> Unit,
    onToggleEnabled: (BackgroundTaskItem) -> Unit,
    onRunNow: (Long) -> Unit,
    onDeleteTask: (Long) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var showEditor by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<BackgroundTaskItem?>(null) }

    val queuedMsg = stringResource(R.string.auto_run_queued)
    val notifDeniedMsg = stringResource(R.string.tasks_test_notif_denied)

    var pendingRunId by remember { mutableStateOf<Long?>(null) }
    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val id = pendingRunId
        pendingRunId = null
        if (granted && id != null) {
            onRunNow(id)
            onShowMessage(queuedMsg)
        } else if (!granted) {
            onShowMessage(notifDeniedMsg)
        }
    }

    val triggerRunWithPermCheck: (Long) -> Unit = { taskId ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingRunId = taskId
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onRunNow(taskId)
            onShowMessage(queuedMsg)
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingTask = null
                    showEditor = true
                },
                modifier = Modifier.testTag("auto_add_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.auto_add))
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                ),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .padding(top = 8.dp)
            ) {
                Text(
                    text = stringResource(R.string.auto_workmanager_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }

            if (tasks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 720.dp)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(R.string.auto_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 720.dp)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(tasks, key = { it.id }) { task ->
                        AutomationTaskCard(
                            task = task,
                            language = language,
                            onToggleEnabled = { onToggleEnabled(task) },
                            onRunNow = { triggerRunWithPermCheck(task.id) },
                            onEdit = {
                                editingTask = task
                                showEditor = true
                            },
                            onDelete = { onDeleteTask(task.id) }
                        )
                    }
                }
            }
        }
    }

    if (showEditor) {
        AutomationEditorDialog(
            initial = editingTask,
            language = language,
            onDismiss = { showEditor = false },
            onSave = { item ->
                onSaveTask(item)
                showEditor = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AutomationTaskCard(
    task: BackgroundTaskItem,
    language: AppLanguage,
    onToggleEnabled: () -> Unit,
    onRunNow: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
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
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = TaskScheduleHelper.taskTypeLabel(task.taskType, language),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = task.isEnabled,
                    onCheckedChange = { onToggleEnabled() }
                )
            }

            if (task.promptOrTopic.isNotBlank()) {
                Text(
                    text = task.promptOrTopic,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AssistChip(
                    onClick = {},
                    label = { Text(TaskScheduleHelper.formatIntervalLabel(task.intervalMinutes, language)) }
                )
                AssistChip(
                    onClick = {},
                    label = {
                        Text(
                            if (task.lastRunAtMillis != null) {
                                stringResource(
                                    R.string.auto_last_run,
                                    ReminderTime.formatDateTime(task.lastRunAtMillis),
                                    task.lastRunStatus
                                )
                            } else {
                                stringResource(R.string.auto_never_run)
                            }
                        )
                    }
                )
            }

            if (task.lastRunSummary.isNotBlank()) {
                Text(
                    text = task.lastRunSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onRunNow,
                    modifier = Modifier.testTag("auto_run_now_${task.id}")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(" " + stringResource(R.string.auto_run_now))
                }
                Row {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.auto_edit))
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AutomationEditorDialog(
    initial: BackgroundTaskItem?,
    language: AppLanguage,
    onDismiss: () -> Unit,
    onSave: (BackgroundTaskItem) -> Unit
) {
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var selectedType by remember { mutableStateOf(initial?.taskType ?: BackgroundTaskType.DAILY_BRIEFING) }
    var topic by remember { mutableStateOf(initial?.promptOrTopic.orEmpty()) }
    var intervalMinutes by remember { mutableLongStateOf(initial?.intervalMinutes ?: 1440L) }

    val intervals = listOf(
        15L to R.string.auto_interval_15m,
        60L to R.string.auto_interval_1h,
        360L to R.string.auto_interval_6h,
        720L to R.string.auto_interval_12h,
        1440L to R.string.auto_interval_24h
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.auto_add else R.string.auto_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.auto_title_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auto_title_input")
                )

                Text(
                    text = stringResource(R.string.auto_type_label),
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BackgroundTaskType.entries.forEach { t ->
                        FilterChip(
                            selected = selectedType == t,
                            onClick = { selectedType = t },
                            label = { Text(TaskScheduleHelper.taskTypeLabel(t, language)) }
                        )
                    }
                }

                if (selectedType == BackgroundTaskType.AI_TOPIC_CHECK) {
                    OutlinedTextField(
                        value = topic,
                        onValueChange = { topic = it },
                        label = { Text(stringResource(R.string.auto_topic_label)) },
                        minLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auto_topic_input")
                    )
                }

                Text(
                    text = stringResource(R.string.auto_interval_label),
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    intervals.forEach { (mins, labelRes) ->
                        FilterChip(
                            selected = intervalMinutes == mins,
                            onClick = { intervalMinutes = mins },
                            label = { Text(stringResource(labelRes)) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank(),
                onClick = {
                    onSave(
                        (initial ?: BackgroundTaskItem(title = "")).copy(
                            title = title.trim(),
                            taskType = selectedType,
                            promptOrTopic = topic.trim(),
                            intervalMinutes = intervalMinutes,
                            isEnabled = initial?.isEnabled ?: true,
                            requiresNetwork = selectedType == BackgroundTaskType.AI_TOPIC_CHECK
                        )
                    )
                },
                modifier = Modifier.testTag("auto_save_btn")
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
