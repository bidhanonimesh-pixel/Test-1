package com.example

import android.Manifest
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.data.AppTab
import com.example.service.LiveVoiceState
import com.example.service.OmniCallService
import com.example.ui.OmniViewModel
import com.example.ui.components.FloatingOmniBottomBar
import com.example.ui.components.SettingsBottomSheet
import com.example.ui.screens.ChatPersonaScreen
import com.example.ui.screens.ControlStudioScreen
import com.example.ui.screens.EvolveScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.TasksSkillsScreen
import com.example.ui.theme.LocalOmniTokens
import com.example.ui.theme.OmniPersonaTheme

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

@Composable
private fun OmniPersonaApp(viewModel: OmniViewModel) {
    val context = LocalContext.current
    val tokens = LocalOmniTokens.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val telemetry by viewModel.voiceTelemetry.collectAsStateWithLifecycle()
    val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
    val liveMood by viewModel.liveMood.collectAsStateWithLifecycle()
    val isThinking by viewModel.isThinking.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val files by viewModel.files.collectAsStateWithLifecycle()
    val evolveHistory by viewModel.evolveHistory.collectAsStateWithLifecycle()
    val skills by viewModel.skills.collectAsStateWithLifecycle()
    val osLogs by viewModel.osLogs.collectAsStateWithLifecycle()
    val agentSteps by viewModel.agentSteps.collectAsStateWithLifecycle()
    val wsConnected by viewModel.wsConnected.collectAsStateWithLifecycle()
    val wsStatus by viewModel.wsStatus.collectAsStateWithLifecycle()
    val showSettings by viewModel.showSettings.collectAsStateWithLifecycle()
    val apiTestStatus by viewModel.apiTestStatus.collectAsStateWithLifecycle()
    val isTestingApi by viewModel.isTestingApi.collectAsStateWithLifecycle()
    val banner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val studioFormat by viewModel.studioFormat.collectAsStateWithLifecycle()
    val studioFileName by viewModel.studioFileName.collectAsStateWithLifecycle()
    val studioCode by viewModel.studioCode.collectAsStateWithLifecycle()
    val evolvePatchCode by viewModel.evolvePatchCode.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val uiScope = rememberCoroutineScope()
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

    // Runtime mic & notification permission launcher
    val voicePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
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
                        onToggleOverlay = { viewModel.toggleFloatingOrb() },
                        onOpenAccessibilitySettings = {
                            safeOpenSettings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        },
                        onOpenOverlaySettings = {
                            safeOpenSettings(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                            )
                        },
                        onOpenKeyboardSettings = {
                            safeOpenSettings(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                        },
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
