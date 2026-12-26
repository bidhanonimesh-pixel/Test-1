package com.example

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.data.AppTab
import com.example.data.PhoneFileItem
import com.example.service.LiveVoiceState
import com.example.service.OmniCallService
import com.example.service.PermissionManager
import com.example.ui.OmniViewModel
import com.example.ui.components.FloatingOmniBottomBar
import com.example.ui.components.PermissionsBottomSheet
import com.example.ui.components.SettingsBottomSheet
import com.example.ui.screens.ChatPersonaScreen
import com.example.ui.screens.ControlStudioScreen
import com.example.ui.screens.EvolveScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.TasksSkillsScreen
import com.example.ui.theme.LocalOmniTokens
import com.example.ui.theme.OmniPersonaTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            val viewModel: OmniViewModel = viewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            OmniPersonaTheme(
                preset = settings.themePreset,
                cornerRadiusDp = settings.cornerRadiusDp,
                customAccentHex = settings.customAccentHex
            ) {
                OmniPersonaApp(viewModel = viewModel)
            }
        }
    }
}

@SuppressLint("BatteryLife")
@Composable
private fun OmniPersonaApp(viewModel: OmniViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val tokens = LocalOmniTokens.current

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val settingsLoaded by viewModel.settingsLoaded.collectAsStateWithLifecycle()
    val telemetry by viewModel.voiceTelemetry.collectAsStateWithLifecycle()
    val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
    val liveMood by viewModel.liveMood.collectAsStateWithLifecycle()
    val isThinking by viewModel.isThinking.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val files by viewModel.files.collectAsStateWithLifecycle()
    val phoneFiles by viewModel.phoneFiles.collectAsStateWithLifecycle()
    val remindersTasks by viewModel.remindersTasks.collectAsStateWithLifecycle()
    val waMessages by viewModel.waMessages.collectAsStateWithLifecycle()
    val evolveHistory by viewModel.evolveHistory.collectAsStateWithLifecycle()
    val skills by viewModel.skills.collectAsStateWithLifecycle()
    val osLogs by viewModel.osLogs.collectAsStateWithLifecycle()
    val agentSteps by viewModel.agentSteps.collectAsStateWithLifecycle()
    val wsConnected by viewModel.wsConnected.collectAsStateWithLifecycle()
    val wsStatus by viewModel.wsStatus.collectAsStateWithLifecycle()
    val showSettings by viewModel.showSettings.collectAsStateWithLifecycle()
    val showPermissionsSheet by viewModel.showPermissionsSheet.collectAsStateWithLifecycle()
    val apiTestStatus by viewModel.apiTestStatus.collectAsStateWithLifecycle()
    val isTestingApi by viewModel.isTestingApi.collectAsStateWithLifecycle()
    val banner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val studioFormat by viewModel.studioFormat.collectAsStateWithLifecycle()
    val studioFileName by viewModel.studioFileName.collectAsStateWithLifecycle()
    val studioCode by viewModel.studioCode.collectAsStateWithLifecycle()
    val evolvePatchCode by viewModel.evolvePatchCode.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val uiScope = rememberCoroutineScope()

    var permissionsSnapshot by remember(settings.safTreeUri) {
        mutableStateOf(PermissionManager.snapshot(context, settings.safTreeUri))
    }

    // Refresh permissions live whenever the user returns from Android Settings
    DisposableEffect(lifecycleOwner, settings.safTreeUri) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionsSnapshot = PermissionManager.snapshot(context, settings.safTreeUri)
                if (settings.safTreeUri.isNotBlank()) {
                    viewModel.refreshPhoneFiles(settings.safTreeUri)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Auto-open Permissions Setup Center once on first launch after DataStore loads
    LaunchedEffect(settingsLoaded, settings.hasSeenPermissionsPrompt) {
        if (settingsLoaded && !settings.hasSeenPermissionsPrompt) {
            permissionsSnapshot = PermissionManager.snapshot(context, settings.safTreeUri)
            if (!permissionsSnapshot.hasCoreControl) {
                viewModel.setShowPermissionsSheet(true)
            }
            viewModel.onPermissionsPromptSeen()
        }
    }

    val safeOpenSettings: (Intent) -> Unit = { intent ->
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            uiScope.launch { snackbarHostState.showSnackbar("এই ডিভাইসে সেটিংস পেজটি পাওয়া যায়নি") }
        } catch (e: Exception) {
            uiScope.launch { snackbarHostState.showSnackbar("সেটিংস খুলতে সমস্যা হয়েছে: ${e.localizedMessage ?: "error"}") }
        }
    }

    LaunchedEffect(banner) {
        if (!banner.isNullOrBlank()) {
            snackbarHostState.showSnackbar(banner!!)
            viewModel.dismissBanner()
        }
    }

    // Zero-permission Android Photo Picker for custom companion avatar
    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            viewModel.updateSettings { it.copy(customAvatarUri = uri.toString()) }
        }
    }

    // Batch runtime permissions launcher (Mic, Notifications, Calls, Contacts, SMS, Bluetooth)
    val allRuntimePermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissionsSnapshot = PermissionManager.snapshot(context, settings.safTreeUri)
        uiScope.launch {
            snackbarHostState.showSnackbar("পারমিশন আপডেট হয়েছে (${permissionsSnapshot.grantedCount}/${permissionsSnapshot.totalCount})")
        }
    }

    // SAF folder picker for real phone files access (Play-compliant)
    val safFolderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            try {
                context.contentResolver.takePersistableUriPermission(uri, flags)
            } catch (_: Exception) {
            }
            viewModel.onSafFolderGranted(uri.toString())
            permissionsSnapshot = PermissionManager.snapshot(context, uri.toString())
        }
    }

    // Pending copy/move target folder picker
    var pendingFileOp by remember { mutableStateOf<Pair<PhoneFileItem, Boolean>?>(null) } // Boolean = isMove
    val safTargetFolderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { targetUri ->
        val op = pendingFileOp
        pendingFileOp = null
        if (targetUri != null && op != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            try {
                context.contentResolver.takePersistableUriPermission(targetUri, flags)
            } catch (_: Exception) {
            }
            val (item, isMove) = op
            if (isMove) {
                viewModel.movePhoneFileToFolder(item, targetUri.toString())
            } else {
                viewModel.copyPhoneFileToFolder(item, targetUri.toString())
            }
        }
    }

    // Runtime mic & notification permission launcher for quick voice toggle
    val voicePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        permissionsSnapshot = PermissionManager.snapshot(context, settings.safTreeUri)
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true
        if (micGranted) {
            viewModel.toggleMasterVoice()
        }
    }

    val startOrToggleVoice: () -> Unit = {
        val micOk = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (micOk || telemetry.isMasterSwitchOn) {
            viewModel.toggleMasterVoice()
        } else {
            val perms = buildList {
                add(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }.toTypedArray()
            voicePermissionLauncher.launch(perms)
        }
    }

    val openAccessibility = { safeOpenSettings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
    val openOverlay = {
        safeOpenSettings(
            Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
        )
    }
    val openKeyboard = { safeOpenSettings(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
    val openWriteSettings = {
        safeOpenSettings(
            Intent(
                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.parse("package:${context.packageName}")
            )
        )
    }
    val openBatterySettings = {
        safeOpenSettings(
            Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:${context.packageName}")
            )
        )
    }
    val openNotificationListener = {
        safeOpenSettings(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    // Back handler returns to Home from secondary tabs
    if (currentTab != AppTab.HOME) {
        BackHandler { viewModel.selectTab(AppTab.HOME) }
    }

    val stagePreviewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_obsidian_stage_1798227980944)
    } else null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(tokens.bgTop, tokens.bgMid, tokens.bgBottom)
                )
            )
    ) {
        if (!tokens.isLight) {
            AsyncImage(
                model = R.drawable.img_obsidian_stage_1798227980944,
                contentDescription = null,
                placeholder = stagePreviewPainter,
                error = stagePreviewPainter,
                contentScale = ContentScale.Crop,
                alpha = 0.42f,
                modifier = Modifier.fillMaxSize()
            )
        }

        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(top = innerPadding.calculateTopPadding() * 0f)
            ) {
                when (currentTab) {
                    AppTab.HOME -> HomeScreen(
                        settings = settings,
                        telemetry = telemetry,
                        liveMood = liveMood,
                        isThinking = isThinking,
                        mountedWidgets = viewModel.parseMountedWidgets(settings.mountedWidgetsJson),
                        onToggleMasterVoice = startOrToggleVoice,
                        onBargeInOrToggle = {
                            if (telemetry.state == LiveVoiceState.SPEAKING) {
                                viewModel.bargeInStopSpeaking()
                            } else {
                                startOrToggleVoice()
                            }
                        },
                        onPickAvatar = {
                            avatarPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onOpenSettings = { viewModel.setShowSettings(true) },
                        grantedPermissionsCount = permissionsSnapshot.grantedCount,
                        totalPermissionsCount = permissionsSnapshot.totalCount,
                        onOpenPermissions = {
                            permissionsSnapshot = PermissionManager.snapshot(context, settings.safTreeUri)
                            viewModel.setShowPermissionsSheet(true)
                        },
                        onSendText = { viewModel.processUserMessage(it, fromVoice = false) },
                        onSelectPersona = { viewModel.selectPersona(it) },
                        onNavigate = { viewModel.selectTab(it) }
                    )

                    AppTab.CHAT -> ChatPersonaScreen(
                        settings = settings,
                        liveMood = liveMood,
                        messages = messages,
                        memories = memories,
                        onSelectPersona = { viewModel.selectPersona(it) },
                        onSendMessage = { viewModel.processUserMessage(it, fromVoice = false) },
                        onTriggerProactive = { viewModel.triggerProactiveCheckIn() },
                        onAddMemory = { cat, content -> viewModel.addMemory(cat, content) },
                        onDeleteMemory = { viewModel.deleteMemory(it) },
                        onClearChat = { viewModel.clearChat() }
                    )

                    AppTab.CONTROL -> ControlStudioScreen(
                        telemetry = telemetry,
                        osLogs = osLogs,
                        wsConnected = wsConnected,
                        wsStatus = wsStatus,
                        studioFormat = studioFormat,
                        studioFileName = studioFileName,
                        studioCode = studioCode,
                        savedFiles = files,
                        phoneFiles = phoneFiles,
                        hasFolderAccess = permissionsSnapshot.folderAccess,
                        grantedPermissionsCount = permissionsSnapshot.grantedCount,
                        totalPermissionsCount = permissionsSnapshot.totalCount,
                        onOpenPermissions = {
                            permissionsSnapshot = PermissionManager.snapshot(context, settings.safTreeUri)
                            viewModel.setShowPermissionsSheet(true)
                        },
                        onQuickVoiceCommand = { viewModel.processUserMessage(it, fromVoice = false) },
                        onToggleOverlay = { viewModel.toggleFloatingOrb() },
                        onOpenAccessibilitySettings = openAccessibility,
                        onOpenOverlaySettings = openOverlay,
                        onOpenKeyboardSettings = openKeyboard,
                        onPickPhoneFolder = { safFolderPickerLauncher.launch(null) },
                        onRefreshPhoneFiles = { viewModel.refreshPhoneFiles() },
                        onCreatePhoneFile = { name, content -> viewModel.createPhoneFile(name, content) },
                        onReadPhoneFile = { item, cb -> viewModel.readPhoneFile(item, cb) },
                        onSavePhoneFileEdit = { uri, content -> viewModel.savePhoneFileEdit(uri, content) },
                        onRequestCopyPhoneFile = { item ->
                            pendingFileOp = item to false
                            safTargetFolderPickerLauncher.launch(null)
                        },
                        onRequestMovePhoneFile = { item ->
                            pendingFileOp = item to true
                            safTargetFolderPickerLauncher.launch(null)
                        },
                        onDeletePhoneFile = { viewModel.deletePhoneFile(it) },
                        onOpenPhoneFileExternal = { viewModel.openPhoneFileExternal(it) },
                        onAnswerCall = { OmniCallService.answerRingingCall(context) },
                        onEndCall = { OmniCallService.endCurrentCall(context) },
                        onToggleServer = { viewModel.toggleServerConnection() },
                        onSelectFormat = { viewModel.setStudioFormat(it) },
                        onChangeFileName = { viewModel.updateStudioFileName(it) },
                        onChangeCode = { viewModel.updateStudioCode(it) },
                        onRegenerateTemplate = { viewModel.regenerateTemplate() },
                        onSaveFile = { viewModel.saveStudioFile() },
                        onLoadFile = { viewModel.loadFileIntoStudio(it) },
                        onDeleteFile = { viewModel.deleteFile(it) }
                    )

                    AppTab.TASKS -> TasksSkillsScreen(
                        agentSteps = agentSteps,
                        skills = skills,
                        remindersTasks = remindersTasks,
                        waMessages = waMessages,
                        waAutoReplyEnabled = settings.waAutoReplyEnabled,
                        waGroupAutoReply = settings.waGroupAutoReply,
                        hasNotificationAccess = permissionsSnapshot.notificationAccess,
                        onAddReminder = { title, isAlarm -> viewModel.addReminderTask(title, isAlarm) },
                        onToggleReminderDone = { id, done -> viewModel.toggleReminderDone(id, done) },
                        onDeleteReminder = { viewModel.deleteReminderTask(it) },
                        onSetWaAutoReply = { viewModel.setWaAutoReply(it) },
                        onSetWaGroupAutoReply = { viewModel.setWaGroupAutoReply(it) },
                        onSummarizeWaGroups = { viewModel.summarizeWhatsAppGroups() },
                        onClearWaMessages = { viewModel.clearWaMessages() },
                        onOpenNotificationAccess = openNotificationListener,
                        onRunGoal = { viewModel.runMultiAgentGoal(it) },
                        onToggleSkill = { id, en -> viewModel.toggleSkill(id, en) },
                        onAddSkill = { name, desc, cat -> viewModel.addCustomSkill(name, desc, cat) },
                        onDeleteSkill = { viewModel.deleteSkill(it) }
                    )

                    AppTab.EVOLVE -> EvolveScreen(
                        settings = settings,
                        patchCode = evolvePatchCode,
                        history = evolveHistory,
                        onPatchCodeChange = { viewModel.updateEvolvePatchCode(it) },
                        onGeneratePatch = { viewModel.generateEvolvePatch(it) },
                        onApplyLivePatch = { viewModel.applyLiveEvolvePatch(it) },
                        onRollback = { viewModel.rollbackLatestPatch() },
                        onResetDefault = { viewModel.resetEvolveDefaults() }
                    )
                }

                FloatingOmniBottomBar(
                    currentTab = currentTab,
                    isLiveVoiceOn = telemetry.isMasterSwitchOn,
                    onSelectTab = { viewModel.selectTab(it) },
                    onCenterOrbClick = startOrToggleVoice,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }

        if (showPermissionsSheet) {
            PermissionsBottomSheet(
                snapshot = permissionsSnapshot,
                onDismiss = {
                    viewModel.setShowPermissionsSheet(false)
                    viewModel.onPermissionsPromptSeen()
                },
                onRequestAllRuntime = {
                    allRuntimePermissionsLauncher.launch(PermissionManager.runtimePermissionsList())
                },
                onOpenAccessibility = openAccessibility,
                onOpenOverlay = openOverlay,
                onOpenKeyboard = openKeyboard,
                onOpenWriteSettings = openWriteSettings,
                onOpenBatterySettings = openBatterySettings,
                onPickPhoneFolder = { safFolderPickerLauncher.launch(null) },
                onOpenNotificationListener = openNotificationListener
            )
        }

        if (showSettings) {
            SettingsBottomSheet(
                settings = settings,
                apiTestStatus = apiTestStatus,
                isTestingApi = isTestingApi,
                onDismiss = { viewModel.setShowSettings(false) },
                onUpdateSettings = { viewModel.updateSettings(it) },
                onTestApi = { viewModel.testApiConnection() },
                onTestVoice = { viewModel.testVoiceSample() }
            )
        }
    }
}
