package com.example

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Badge
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.model.AppLanguage
import com.example.privacy.LocaleHelper
import com.example.ui.navigation.JarvisRoutes
import com.example.ui.screens.AutomationsScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FilesScreen
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.PrivacyScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SkillsScreen
import com.example.ui.screens.TasksScreen
import com.example.ui.theme.JarvisTheme
import com.example.vm.JarvisViewModel
import com.example.vm.JarvisViewModelFactory
import kotlinx.coroutines.launch

private const val LOCALE_MIRROR_PREFS = "jarvis_locale_mirror"
private const val KEY_LOCALE_CODE = "lang_code"

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        val prefs = newBase.getSharedPreferences(LOCALE_MIRROR_PREFS, Context.MODE_PRIVATE)
        val lang = AppLanguage.fromCode(prefs.getString(KEY_LOCALE_CODE, AppLanguage.URDU.code))
        super.attachBaseContext(LocaleHelper.wrapContext(newBase, lang))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appContainer = (application as JarvisApp).container

        setContent {
            val vm: JarvisViewModel = viewModel(factory = JarvisViewModelFactory(appContainer))
            val settings by vm.settings.collectAsStateWithLifecycle()
            val isUrdu = settings.language == AppLanguage.URDU
            val layoutDirection = if (isUrdu) LayoutDirection.Rtl else LayoutDirection.Ltr

            CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                JarvisTheme(themeMode = settings.themeMode, isUrdu = isUrdu) {
                    JarvisAppShell(
                        vm = vm,
                        onLanguageChanged = { newLang ->
                            getSharedPreferences(LOCALE_MIRROR_PREFS, Context.MODE_PRIVATE)
                                .edit()
                                .putString(KEY_LOCALE_CODE, newLang.code)
                                .apply()
                            vm.setLanguage(newLang)
                            recreate()
                        }
                    )
                }
            }
        }
    }
}

private data class DrawerDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
    val badgeCount: Int = 0
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JarvisAppShell(
    vm: JarvisViewModel,
    onLanguageChanged: (AppLanguage) -> Unit
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val messages by vm.messages.collectAsStateWithLifecycle()
    val memories by vm.memories.collectAsStateWithLifecycle()
    val skills by vm.skills.collectAsStateWithLifecycle()
    val reminders by vm.reminders.collectAsStateWithLifecycle()
    val activityLogs by vm.activityLogs.collectAsStateWithLifecycle()
    val safeFolders by vm.safeFolders.collectAsStateWithLifecycle()
    val backgroundTasks by vm.backgroundTasks.collectAsStateWithLifecycle()
    val draftText by vm.draftText.collectAsStateWithLifecycle()
    val attachedImage by vm.attachedImage.collectAsStateWithLifecycle()
    val isGenerating by vm.isGenerating.collectAsStateWithLifecycle()
    val agentStatus by vm.agentStatus.collectAsStateWithLifecycle()
    val prefilledReminderTitle by vm.prefilledReminderTitle.collectAsStateWithLifecycle()
    val latestSpokenReply by vm.latestSpokenReply.collectAsStateWithLifecycle()
    val keyPreviews by vm.keyPreviews.collectAsStateWithLifecycle()
    val mcpTools by vm.mcpTools.collectAsStateWithLifecycle()
    val isAiConfigured by vm.isAiConfigured.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: JarvisRoutes.ROUTE_CHAT
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val showMessage: (String) -> Unit = { msg ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    val pendingRemindersCount = remember(reminders) { reminders.count { !it.isCompleted } }
    val activeAutomationsCount = remember(backgroundTasks) { backgroundTasks.count { it.isEnabled } }

    val destinations = remember(memories.size, pendingRemindersCount, safeFolders.size, activeAutomationsCount) {
        listOf(
            DrawerDestination(
                route = JarvisRoutes.ROUTE_CHAT,
                labelRes = R.string.nav_chat,
                selectedIcon = Icons.Rounded.ChatBubble,
                unselectedIcon = Icons.Outlined.ChatBubbleOutline,
                testTag = "nav_tab_chat"
            ),
            DrawerDestination(
                route = JarvisRoutes.ROUTE_DASHBOARD,
                labelRes = R.string.nav_dashboard,
                selectedIcon = Icons.Rounded.Dashboard,
                unselectedIcon = Icons.Outlined.Dashboard,
                testTag = "nav_tab_dashboard"
            ),
            DrawerDestination(
                route = JarvisRoutes.ROUTE_FILES,
                labelRes = R.string.nav_files,
                selectedIcon = Icons.Rounded.FolderOpen,
                unselectedIcon = Icons.Outlined.FolderOpen,
                testTag = "nav_tab_files",
                badgeCount = safeFolders.size
            ),
            DrawerDestination(
                route = JarvisRoutes.ROUTE_AUTOMATIONS,
                labelRes = R.string.nav_automations,
                selectedIcon = Icons.Rounded.Schedule,
                unselectedIcon = Icons.Outlined.Schedule,
                testTag = "nav_tab_automations",
                badgeCount = activeAutomationsCount
            ),
            DrawerDestination(
                route = JarvisRoutes.ROUTE_MEMORY,
                labelRes = R.string.nav_memory,
                selectedIcon = Icons.Rounded.Psychology,
                unselectedIcon = Icons.Outlined.Psychology,
                testTag = "nav_tab_memory",
                badgeCount = memories.size
            ),
            DrawerDestination(
                route = JarvisRoutes.ROUTE_SKILLS,
                labelRes = R.string.nav_skills,
                selectedIcon = Icons.Rounded.AutoAwesome,
                unselectedIcon = Icons.Outlined.AutoAwesome,
                testTag = "nav_tab_skills"
            ),
            DrawerDestination(
                route = JarvisRoutes.ROUTE_TASKS,
                labelRes = R.string.nav_tasks,
                selectedIcon = Icons.Rounded.Notifications,
                unselectedIcon = Icons.Outlined.Notifications,
                testTag = "nav_tab_tasks",
                badgeCount = pendingRemindersCount
            ),
            DrawerDestination(
                route = JarvisRoutes.ROUTE_SETTINGS,
                labelRes = R.string.nav_settings,
                selectedIcon = Icons.Rounded.Settings,
                unselectedIcon = Icons.Outlined.Settings,
                testTag = "nav_tab_settings"
            ),
            DrawerDestination(
                route = JarvisRoutes.ROUTE_PRIVACY,
                labelRes = R.string.nav_privacy,
                selectedIcon = Icons.Rounded.Shield,
                unselectedIcon = Icons.Outlined.Shield,
                testTag = "nav_tab_privacy"
            )
        )
    }

    val navigateToRoute: (String) -> Unit = { route ->
        scope.launch { drawerState.close() }
        if (currentRoute != route) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val drawerContentBody: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.secondary
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(
                            if (isAiConfigured) R.string.provider_status_connected
                            else R.string.provider_status_not_configured
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isAiConfigured) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            NavigationDrawerItem(
                label = { Text(stringResource(R.string.chat_new_chat)) },
                selected = false,
                onClick = {
                    vm.clearChatHistory()
                    navigateToRoute(JarvisRoutes.ROUTE_CHAT)
                },
                icon = { Icon(Icons.Rounded.AddComment, contentDescription = null) },
                modifier = Modifier
                    .padding(NavigationDrawerItemDefaults.ItemPadding)
                    .testTag("drawer_new_chat")
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp))

            destinations.forEach { dest ->
                val selected = currentRoute == dest.route
                NavigationDrawerItem(
                    label = { Text(stringResource(dest.labelRes)) },
                    selected = selected,
                    onClick = { navigateToRoute(dest.route) },
                    icon = {
                        Icon(
                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                            contentDescription = null
                        )
                    },
                    badge = if (dest.badgeCount > 0) {
                        { Badge { Text(dest.badgeCount.toString()) } }
                    } else null,
                    modifier = Modifier
                        .padding(NavigationDrawerItemDefaults.ItemPadding)
                        .testTag(dest.testTag)
                )
            }
        }
    }

    val mainScaffold: @Composable (showMenuButton: Boolean) -> Unit = { showMenuButton ->
        val isChat = currentRoute == JarvisRoutes.ROUTE_CHAT
        val titleRes = when (currentRoute) {
            JarvisRoutes.ROUTE_DASHBOARD -> R.string.dashboard_title
            JarvisRoutes.ROUTE_FILES -> R.string.files_title
            JarvisRoutes.ROUTE_AUTOMATIONS -> R.string.auto_title
            JarvisRoutes.ROUTE_MEMORY -> R.string.memory_title
            JarvisRoutes.ROUTE_SKILLS -> R.string.skills_title
            JarvisRoutes.ROUTE_TASKS -> R.string.tasks_title
            JarvisRoutes.ROUTE_SETTINGS -> R.string.settings_title
            JarvisRoutes.ROUTE_PRIVACY -> R.string.privacy_title
            else -> R.string.chat_title
        }

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(titleRes),
                                fontWeight = FontWeight.SemiBold
                            )
                            if (isChat) {
                                Surface(
                                    onClick = { navigateToRoute(JarvisRoutes.ROUTE_SETTINGS) },
                                    shape = CircleShape,
                                    color = if (isAiConfigured) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    modifier = Modifier.testTag("topbar_api_status_pill")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isAiConfigured) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.tertiary
                                                )
                                        )
                                        Text(
                                            text = stringResource(
                                                when {
                                                    settings.offlineOnlyMode -> R.string.topbar_offline_mode
                                                    isAiConfigured -> R.string.topbar_ready
                                                    else -> R.string.topbar_add_key
                                                }
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isAiConfigured) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    },
                    navigationIcon = {
                        if (!isChat) {
                            IconButton(
                                onClick = { navController.popBackStack() },
                                modifier = Modifier.testTag("topbar_back_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.nav_back)
                                )
                            }
                        } else if (showMenuButton) {
                            IconButton(
                                onClick = { scope.launch { drawerState.open() } },
                                modifier = Modifier.testTag("topbar_menu_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Menu,
                                    contentDescription = stringResource(R.string.nav_menu)
                                )
                            }
                        }
                    },
                    actions = {
                        if (isChat) {
                            val autoSpeakOnMsg = stringResource(R.string.chat_auto_speak_on)
                            val autoSpeakOffMsg = stringResource(R.string.chat_auto_speak_off)
                            IconButton(
                                onClick = {
                                    val next = !settings.ttsAutoSpeak
                                    vm.setTtsAutoSpeak(next)
                                    showMessage(if (next) autoSpeakOnMsg else autoSpeakOffMsg)
                                },
                                modifier = Modifier.testTag("topbar_tts_toggle_btn")
                            ) {
                                Icon(
                                    imageVector = if (settings.ttsAutoSpeak) {
                                        Icons.AutoMirrored.Rounded.VolumeUp
                                    } else {
                                        Icons.AutoMirrored.Rounded.VolumeOff
                                    },
                                    contentDescription = stringResource(R.string.settings_tts_toggle),
                                    tint = if (settings.ttsAutoSpeak) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (messages.isNotEmpty()) {
                                IconButton(
                                    onClick = { vm.clearChatHistory() },
                                    modifier = Modifier.testTag("topbar_new_chat_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AddComment,
                                        contentDescription = stringResource(R.string.chat_new_chat)
                                    )
                                }
                            }
                            IconButton(
                                onClick = { navigateToRoute(JarvisRoutes.ROUTE_SETTINGS) },
                                modifier = Modifier.testTag("topbar_settings_btn")
                            ) {
                                Icon(
                                    imageVector = if (isAiConfigured) Icons.Rounded.Settings else Icons.Rounded.Key,
                                    contentDescription = stringResource(R.string.nav_settings),
                                    tint = if (isAiConfigured) MaterialTheme.colorScheme.onSurface
                                    else MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = JarvisRoutes.ROUTE_CHAT,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                composable(JarvisRoutes.ROUTE_CHAT) {
                    ChatScreen(
                        messages = messages,
                        draftText = draftText,
                        attachedImage = attachedImage,
                        isGenerating = isGenerating,
                        agentStatus = agentStatus,
                        isAiConfigured = isAiConfigured,
                        isOnline = vm.isOnline(),
                        offlineOnlyMode = settings.offlineOnlyMode,
                        reduceAnimations = settings.reduceAnimations,
                        language = settings.language,
                        voiceProvider = settings.voiceProvider,
                        voiceEndpointUrl = settings.resolvedVoiceEndpoint(),
                        elevenLabsVoiceId = settings.elevenLabsVoiceId,
                        apiKeyStore = vm.container.apiKeyStore,
                        httpClient = vm.container.httpClient,
                        latestSpokenReply = latestSpokenReply,
                        onDraftChange = vm::updateDraftText,
                        onQuickPrompt = vm::sendQuickPrompt,
                        onAttachImage = vm::attachImage,
                        onSend = { vm.sendMessage() },
                        onSendVoiceTurn = { vm.sendMessage(forceSpeakReply = true) },
                        onStop = vm::stopGeneration,
                        onSaveNoteAction = vm::saveNoteFromAction,
                        onCreateReminderAction = { title ->
                            vm.requestReminderWithTitle(title)
                            navigateToRoute(JarvisRoutes.ROUTE_TASKS)
                        },
                        onOpenRemindersTab = { navigateToRoute(JarvisRoutes.ROUTE_TASKS) },
                        onOpenSettingsTab = { navigateToRoute(JarvisRoutes.ROUTE_SETTINGS) },
                        onClearSpokenEvent = vm::clearLatestSpokenReply,
                        onShowMessage = showMessage
                    )
                }
                composable(JarvisRoutes.ROUTE_DASHBOARD) {
                    DashboardScreen(
                        settings = settings,
                        isAiConfigured = isAiConfigured,
                        isOnline = vm.isOnline(),
                        memoriesCount = memories.size,
                        skillsCount = skills.size,
                        pendingRemindersCount = pendingRemindersCount,
                        pinnedFoldersCount = safeFolders.size,
                        activeAutomationsCount = activeAutomationsCount,
                        mcpToolsCount = mcpTools.size,
                        logs = activityLogs,
                        onOpenChat = { navigateToRoute(JarvisRoutes.ROUTE_CHAT) },
                        onOpenReminders = { navigateToRoute(JarvisRoutes.ROUTE_TASKS) },
                        onOpenFiles = { navigateToRoute(JarvisRoutes.ROUTE_FILES) },
                        onOpenAutomations = { navigateToRoute(JarvisRoutes.ROUTE_AUTOMATIONS) },
                        onOpenSettings = { navigateToRoute(JarvisRoutes.ROUTE_SETTINGS) },
                        onClearLogs = vm::clearActivityLogs,
                        onShowMessage = showMessage
                    )
                }
                composable(JarvisRoutes.ROUTE_FILES) {
                    FilesScreen(
                        folders = safeFolders,
                        safeFileManager = vm.container.safeFileManager,
                        onPinFolderUri = vm::pinFolderUri,
                        onUnpinFolder = vm::unpinFolder,
                        onAskAiraAboutFile = { fileName, content ->
                            vm.askAiraAboutFile(fileName, content)
                            navigateToRoute(JarvisRoutes.ROUTE_CHAT)
                        },
                        onShowMessage = showMessage
                    )
                }
                composable(JarvisRoutes.ROUTE_AUTOMATIONS) {
                    AutomationsScreen(
                        tasks = backgroundTasks,
                        language = settings.language,
                        onSaveTask = vm::saveBackgroundTask,
                        onToggleEnabled = vm::toggleBackgroundTask,
                        onRunNow = vm::runBackgroundTaskNow,
                        onDeleteTask = vm::deleteBackgroundTask,
                        onShowMessage = showMessage
                    )
                }
                composable(JarvisRoutes.ROUTE_MEMORY) {
                    MemoryScreen(
                        memories = memories,
                        onSaveMemory = vm::saveMemory,
                        onDeleteMemory = vm::deleteMemory,
                        onClearAllMemories = vm::clearAllMemories,
                        onBuildExportJson = vm::buildMemoriesExportJson,
                        onImportJson = vm::importMemoriesJson,
                        onShowMessage = showMessage
                    )
                }
                composable(JarvisRoutes.ROUTE_SKILLS) {
                    SkillsScreen(
                        skills = skills,
                        onToggleSkill = vm::toggleSkill,
                        onSaveSkill = vm::saveSkill,
                        onDeleteCustomSkill = vm::deleteCustomSkill,
                        onImportSkillMarkdown = vm::importSkillMarkdown,
                        onExportSkillsMarkdown = vm::exportSkillsMarkdown,
                        onRunTemplateInChat = { template ->
                            vm.updateDraftText(template)
                            navigateToRoute(JarvisRoutes.ROUTE_CHAT)
                        },
                        onRunSaveNote = vm::saveNoteFromAction,
                        onRunCreateReminder = { title ->
                            if (title.isNotBlank()) vm.requestReminderWithTitle(title)
                            navigateToRoute(JarvisRoutes.ROUTE_TASKS)
                        },
                        onRunOpenSettings = { navigateToRoute(JarvisRoutes.ROUTE_SETTINGS) },
                        onShowMessage = showMessage
                    )
                }
                composable(JarvisRoutes.ROUTE_TASKS) {
                    TasksScreen(
                        reminders = reminders,
                        prefilledTitle = prefilledReminderTitle,
                        canScheduleExactAlarms = vm.canScheduleExactAlarms(),
                        onConsumePrefilledTitle = vm::consumePrefilledReminderTitle,
                        onSaveReminder = vm::saveReminder,
                        onToggleCompleted = vm::toggleReminderCompleted,
                        onDeleteReminder = vm::deleteReminder,
                        onShowMessage = showMessage
                    )
                }
                composable(JarvisRoutes.ROUTE_SETTINGS) {
                    SettingsScreen(
                        settings = settings,
                        isAiConfigured = isAiConfigured,
                        keyPreviews = keyPreviews,
                        mcpTools = mcpTools,
                        onSaveApiKey = vm::saveApiKey,
                        onDeleteApiKey = vm::deleteApiKey,
                        onTestApiKey = vm::testApiKey,
                        onSetGeminiModel = vm::setGeminiModel,
                        onSetBackupProvider = vm::setBackupProvider,
                        onSetBackupModel = vm::setBackupModel,
                        onSetCustomEndpointUrl = vm::setCustomEndpointUrl,
                        onSetActiveBrain = vm::setActiveBrain,
                        onSetVoiceProvider = vm::setVoiceProvider,
                        onSetVoiceEndpointUrl = vm::setVoiceEndpointUrl,
                        onSetElevenLabsVoiceId = vm::setElevenLabsVoiceId,
                        onSetImageGenProvider = vm::setImageGenProvider,
                        onSetImageGenModel = vm::setImageGenModel,
                        onSetImageGenEndpointUrl = vm::setImageGenEndpointUrl,
                        onSetOfflineOnlyMode = vm::setOfflineOnlyMode,
                        onSetReduceAnimations = vm::setReduceAnimations,
                        onSetMcpServerUrl = vm::setMcpServerUrl,
                        onTestMcpConnection = vm::testMcpConnection,
                        onSetLanguage = onLanguageChanged,
                        onSetThemeMode = vm::setThemeMode,
                        onSetTtsAutoSpeak = vm::setTtsAutoSpeak,
                        onDeleteAllApiKeys = vm::deleteAllApiKeys,
                        onClearChat = vm::clearChatHistory,
                        onBuildFullBackupJson = vm::buildFullBackupJson,
                        onOpenPrivacy = { navigateToRoute(JarvisRoutes.ROUTE_PRIVACY) },
                        onShowMessage = showMessage
                    )
                }
                composable(JarvisRoutes.ROUTE_PRIVACY) {
                    PrivacyScreen(onBack = { navController.popBackStack() })
                }
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val wideScreen = maxWidth >= 680.dp
        if (wideScreen) {
            PermanentNavigationDrawer(
                drawerContent = {
                    PermanentDrawerSheet(modifier = Modifier.width(280.dp)) {
                        drawerContentBody()
                    }
                }
            ) {
                mainScaffold(false)
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(modifier = Modifier.width(290.dp)) {
                        drawerContentBody()
                    }
                }
            ) {
                mainScaffold(true)
            }
        }
    }
}
