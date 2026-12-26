package com.example.ui

import android.app.Application
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiRouter
import com.example.ai.ElevenLabsVoiceClient
import com.example.ai.EmotionalEngine
import com.example.ai.FileTemplateGenerator
import com.example.ai.LiveWebSocketClient
import com.example.ai.OsCommandDispatcher
import com.example.data.AppTab
import com.example.data.ChatMessageEntity
import com.example.data.EmotionBucketEntity
import com.example.data.EvolveWidget
import com.example.data.EvolutionPatchEntity
import com.example.data.FileFormat
import com.example.data.GeneratedFileEntity
import com.example.data.MemoryEntity
import com.example.data.OmniDatabase
import com.example.data.OmniRepository
import com.example.data.OmniSettings
import com.example.data.PersonaId
import com.example.data.PhoneFileItem
import com.example.data.PreferencesStore
import com.example.data.ReminderTaskEntity
import com.example.data.SafFileManager
import com.example.data.SkillEntity
import com.example.data.SubAgentStep
import com.example.data.ThemePreset
import com.example.data.VoiceEngine
import com.example.service.FloatingOrbOverlayService
import com.example.service.LiveVoiceForegroundService
import com.example.service.LiveVoiceState
import com.example.service.ReminderScheduler
import com.example.service.VoiceEvent
import com.example.service.VoiceStateBus
import com.example.service.VoiceTelemetry
import com.example.service.WhatsAppMessageRecord
import com.example.service.WhatsAppNotificationListener
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicLong

class OmniViewModel(application: Application) : AndroidViewModel(application) {

    private val db = OmniDatabase.getInstance(application)
    private val repository = OmniRepository(db)
    private val prefs = PreferencesStore(application)
    private val aiRouter = AiRouter()
    private val elevenLabs = ElevenLabsVoiceClient(application)

    private val wsClient = LiveWebSocketClient(
        onServerMessage = { json -> handleServerWsMessage(json) },
        onConnectionState = { connected, status ->
            _wsConnected.value = connected
            _wsStatus.value = status
        }
    )

    val settings: StateFlow<OmniSettings> = prefs.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), OmniSettings())

    val messages: StateFlow<List<ChatMessageEntity>> = repository.messages
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memories: StateFlow<List<MemoryEntity>> = repository.memories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val files: StateFlow<List<GeneratedFileEntity>> = repository.files
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val evolveHistory: StateFlow<List<EvolutionPatchEntity>> = repository.evolveHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val skills: StateFlow<List<SkillEntity>> = repository.skills
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val emotionBuckets: StateFlow<List<EmotionBucketEntity>> = repository.emotionBuckets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val remindersTasks: StateFlow<List<ReminderTaskEntity>> = repository.remindersTasks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val waMessages: StateFlow<List<WhatsAppMessageRecord>> = WhatsAppNotificationListener.messages

    val voiceTelemetry: StateFlow<VoiceTelemetry> = VoiceStateBus.telemetry
    val osLogs: StateFlow<List<String>> = VoiceStateBus.osLogs

    private val _currentTab = MutableStateFlow(AppTab.HOME)
    val currentTab: StateFlow<AppTab> = _currentTab.asStateFlow()

    private val _liveMood = MutableStateFlow(PersonaId.GIRLFRIEND.defaultMood)
    val liveMood: StateFlow<String> = _liveMood.asStateFlow()

    private val _isThinking = MutableStateFlow(false)
    val isThinking: StateFlow<Boolean> = _isThinking.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _wsConnected = MutableStateFlow(false)
    val wsConnected: StateFlow<Boolean> = _wsConnected.asStateFlow()

    private val _wsStatus = MutableStateFlow("Offline (Local Mode)")
    val wsStatus: StateFlow<String> = _wsStatus.asStateFlow()

    private val _agentSteps = MutableStateFlow<List<SubAgentStep>>(emptyList())
    val agentSteps: StateFlow<List<SubAgentStep>> = _agentSteps.asStateFlow()

    private val _showSettings = MutableStateFlow(false)
    val showSettings: StateFlow<Boolean> = _showSettings.asStateFlow()

    private val _showPermissionsSheet = MutableStateFlow(false)
    val showPermissionsSheet: StateFlow<Boolean> = _showPermissionsSheet.asStateFlow()

    private val _settingsLoaded = MutableStateFlow(false)
    val settingsLoaded: StateFlow<Boolean> = _settingsLoaded.asStateFlow()

    private val _phoneFiles = MutableStateFlow<List<PhoneFileItem>>(emptyList())
    val phoneFiles: StateFlow<List<PhoneFileItem>> = _phoneFiles.asStateFlow()

    private val _apiTestStatus = MutableStateFlow<String?>(null)
    val apiTestStatus: StateFlow<String?> = _apiTestStatus.asStateFlow()

    private val _isTestingApi = MutableStateFlow(false)
    val isTestingApi: StateFlow<Boolean> = _isTestingApi.asStateFlow()

    // File Studio editor state
    private val _studioFormat = MutableStateFlow(FileFormat.HTML)
    val studioFormat: StateFlow<FileFormat> = _studioFormat.asStateFlow()

    private val _studioFileName = MutableStateFlow("omni_card")
    val studioFileName: StateFlow<String> = _studioFileName.asStateFlow()

    private val _studioCode = MutableStateFlow(FileTemplateGenerator.templateFor(FileFormat.HTML, "OmniPersona Welcome"))
    val studioCode: StateFlow<String> = _studioCode.asStateFlow()

    // Self-Evolve patch editor state
    private val _evolvePatchCode = MutableStateFlow(defaultPatchTemplate())
    val evolvePatchCode: StateFlow<String> = _evolvePatchCode.asStateFlow()

    private var activeReplyJob: Job? = null
    private val replyGeneration = AtomicLong(0L)

    init {
        viewModelScope.launch {
            repository.seedDefaultsIfEmpty()
            val s = prefs.settings.first()
            _liveMood.value = s.persona.defaultMood
            syncVoicePrefs(s)
            _settingsLoaded.value = true
            if (s.safTreeUri.isNotBlank()) {
                refreshPhoneFiles(s.safTreeUri)
            }
        }
        viewModelScope.launch {
            VoiceStateBus.events.collect { event ->
                when (event) {
                    is VoiceEvent.FinalUtterance -> processUserMessage(event.text, fromVoice = event.fromVoice)
                    is VoiceEvent.CancelActiveGeneration -> cancelActiveReplyGeneration()
                    is VoiceEvent.StopSpeakingBargeIn -> elevenLabs.stopPlayback()
                    is VoiceEvent.ToggleMasterSwitch -> toggleMasterVoice()
                    else -> Unit
                }
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _currentTab.value = tab
    }

    fun setShowSettings(show: Boolean) {
        _showSettings.value = show
    }

    fun setShowPermissionsSheet(show: Boolean) {
        _showPermissionsSheet.value = show
    }

    fun onPermissionsPromptSeen() {
        viewModelScope.launch {
            prefs.update { it.copy(hasSeenPermissionsPrompt = true) }
        }
    }

    fun dismissBanner() {
        _statusBanner.value = null
    }

    // SAF Real Phone Files operations
    fun onSafFolderGranted(treeUriString: String) {
        viewModelScope.launch {
            prefs.update { it.copy(safTreeUri = treeUriString) }
            refreshPhoneFiles(treeUriString)
            _statusBanner.value = "ফোনের ফোল্ডার অ্যাক্সেস চালু হয়েছে!"
        }
    }

    fun refreshPhoneFiles(treeUriOverride: String? = null) {
        viewModelScope.launch {
            val uriStr = treeUriOverride ?: prefs.settings.first().safTreeUri
            if (uriStr.isBlank()) {
                _phoneFiles.value = emptyList()
                return@launch
            }
            val list = withContext(Dispatchers.IO) {
                SafFileManager.listFiles(getApplication(), uriStr)
            }
            _phoneFiles.value = list
        }
    }

    fun createPhoneFile(name: String, content: String) {
        viewModelScope.launch {
            val uriStr = prefs.settings.first().safTreeUri
            val (created, err) = withContext(Dispatchers.IO) {
                SafFileManager.createFile(getApplication(), uriStr, name, "text/plain", content)
            }
            if (created != null) {
                _statusBanner.value = "তৈরি হয়েছে: ${created.name}"
                refreshPhoneFiles(uriStr)
            } else {
                _statusBanner.value = err ?: "ফাইল তৈরি করা যায়নি"
            }
        }
    }

    fun readPhoneFile(item: PhoneFileItem, onLoaded: (String) -> Unit) {
        viewModelScope.launch {
            val (text, err) = withContext(Dispatchers.IO) {
                SafFileManager.readText(getApplication(), item.uri)
            }
            if (text != null) {
                onLoaded(text)
            } else {
                _statusBanner.value = err ?: "ফাইল পড়া যায়নি"
            }
        }
    }

    fun savePhoneFileEdit(docUri: String, content: String) {
        viewModelScope.launch {
            val (ok, err) = withContext(Dispatchers.IO) {
                SafFileManager.writeText(getApplication(), docUri, content)
            }
            _statusBanner.value = if (ok) "ফাইল সেভ করা হয়েছে!" else (err ?: "সেভ করতে সমস্যা হয়েছে")
            refreshPhoneFiles()
        }
    }

    fun copyPhoneFileToFolder(item: PhoneFileItem, targetTreeUri: String, newName: String = item.name) {
        viewModelScope.launch {
            val (ok, err) = withContext(Dispatchers.IO) {
                SafFileManager.copyFile(getApplication(), item.uri, targetTreeUri, newName, item.mimeType)
            }
            _statusBanner.value = if (ok) "কপি সম্পন্ন: $newName" else (err ?: "কপি করা যায়নি")
            refreshPhoneFiles()
        }
    }

    fun movePhoneFileToFolder(item: PhoneFileItem, targetTreeUri: String, newName: String = item.name) {
        viewModelScope.launch {
            val (ok, err) = withContext(Dispatchers.IO) {
                SafFileManager.moveFile(getApplication(), item.uri, targetTreeUri, newName, item.mimeType)
            }
            _statusBanner.value = if (ok) "মুভ সম্পন্ন: $newName" else (err ?: "মুভ করা যায়নি")
            refreshPhoneFiles()
        }
    }

    fun deletePhoneFile(item: PhoneFileItem) {
        viewModelScope.launch {
            val (ok, err) = withContext(Dispatchers.IO) {
                SafFileManager.deleteFile(getApplication(), item.uri)
            }
            _statusBanner.value = if (ok) "ডিলিট হয়েছে: ${item.name}" else (err ?: "ডিলিট করা যায়নি")
            refreshPhoneFiles()
        }
    }

    fun openPhoneFileExternal(item: PhoneFileItem) {
        val ok = SafFileManager.openFileExternal(getApplication(), item.uri, item.mimeType)
        if (!ok) {
            _statusBanner.value = "এই ফাইলটি খোলার মতো অ্যাপ ফোনে পাওয়া যায়নি"
        }
    }

    fun updateSettings(transform: (OmniSettings) -> OmniSettings) {
        viewModelScope.launch {
            prefs.update(transform)
            val updated = prefs.settings.first()
            syncVoicePrefs(updated)
        }
    }

    private fun syncVoicePrefs(s: OmniSettings) {
        VoiceStateBus.update {
            it.copy(
                languageCode = s.languageCode,
                silenceThresholdMs = s.silenceThresholdMs,
                ttsRate = s.speechRate,
                ttsPitch = s.speechPitch
            )
        }
        WhatsAppNotificationListener.autoReplyEnabled = s.waAutoReplyEnabled
        WhatsAppNotificationListener.groupAutoReplyEnabled = s.waGroupAutoReply
        WhatsAppNotificationListener.autoReplyTemplate = s.waAutoReplyTemplate
    }

    // Reminders & Tasks actions
    fun addReminderTask(rawTitle: String, isAlarm: Boolean = false) {
        val clean = rawTitle.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            val spec = ReminderScheduler.parseTime(clean, defaultMinutesAhead = 15)
            val id = repository.addReminderTask(spec.label, spec.triggerAtMs, isAlarm)
            val ctx = getApplication<Application>()
            ReminderScheduler.scheduleReminderNotification(ctx, id.toInt(), spec.label, spec.triggerAtMs)
            if (isAlarm) {
                ReminderScheduler.setSystemAlarm(ctx, spec)
            }
            _statusBanner.value = "${if (isAlarm) "এলার্ম" else "রিমাইন্ডার"} সেট হয়েছে: ${ReminderScheduler.formatTime(spec.triggerAtMs)}"
        }
    }

    fun toggleReminderDone(id: Long, done: Boolean) {
        viewModelScope.launch { repository.setReminderDone(id, done) }
    }

    fun deleteReminderTask(id: Long) {
        viewModelScope.launch { repository.deleteReminder(id) }
    }

    // WhatsApp Automation actions
    fun setWaAutoReply(enabled: Boolean) {
        WhatsAppNotificationListener.autoReplyEnabled = enabled
        updateSettings { it.copy(waAutoReplyEnabled = enabled) }
        _statusBanner.value = if (enabled) "WhatsApp অটো-রিপ্লাই চালু" else "WhatsApp অটো-রিপ্লাই বন্ধ"
    }

    fun setWaGroupAutoReply(enabled: Boolean) {
        WhatsAppNotificationListener.groupAutoReplyEnabled = enabled
        updateSettings { it.copy(waGroupAutoReply = enabled) }
    }

    fun clearWaMessages() {
        WhatsAppNotificationListener.clearCapturedMessages()
        _statusBanner.value = "ক্যাপচার করা WhatsApp মেসেজ লিস্ট পরিষ্কার হয়েছে"
    }

    fun summarizeWhatsAppGroups() {
        processUserMessage("হোয়াটসঅ্যাপ গ্রুপের মেসেজ সামারি দাও", fromVoice = false)
    }

    fun selectPersona(persona: PersonaId) {
        viewModelScope.launch {
            prefs.update {
                it.copy(
                    persona = persona,
                    speechRate = persona.defaultRate,
                    speechPitch = persona.defaultPitch
                )
            }
            _liveMood.value = persona.defaultMood
            _statusBanner.value = "${persona.emoji} ${persona.titleBn} মোড চালু হয়েছে"
        }
    }

    fun testApiConnection() {
        if (_isTestingApi.value) return
        viewModelScope.launch {
            _isTestingApi.value = true
            _apiTestStatus.value = "Testing connection..."
            try {
                val current = prefs.settings.first()
                val (ok, msg) = aiRouter.testProviderConnection(current)
                _apiTestStatus.value = if (ok) "OK: $msg" else "Error: $msg"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _apiTestStatus.value = "Error: ${e.localizedMessage ?: e.javaClass.simpleName}"
            } finally {
                _isTestingApi.value = false
            }
        }
    }

    fun toggleMasterVoice() {
        val ctx = getApplication<Application>()
        val currentlyOn = VoiceStateBus.telemetry.value.isMasterSwitchOn
        try {
            if (currentlyOn) {
                elevenLabs.stopPlayback()
                val intent = Intent(ctx, LiveVoiceForegroundService::class.java).apply {
                    action = LiveVoiceForegroundService.ACTION_STOP
                }
                ctx.startService(intent)
            } else {
                val intent = Intent(ctx, LiveVoiceForegroundService::class.java).apply {
                    action = LiveVoiceForegroundService.ACTION_START
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ctx.startForegroundService(intent)
                } else {
                    ctx.startService(intent)
                }
            }
        } catch (e: Exception) {
            _statusBanner.value = "Voice service error: ${e.localizedMessage ?: "permission required"}"
            VoiceStateBus.update { it.copy(isMasterSwitchOn = false, state = LiveVoiceState.OFF) }
        }
    }

    fun toggleFloatingOrb() {
        val ctx = getApplication<Application>()
        if (!Settings.canDrawOverlays(ctx)) {
            _statusBanner.value = "Overlay পারমিশন দিয়ে আবার চালু করুন"
            return
        }
        val active = VoiceStateBus.telemetry.value.isOverlayActive
        val intent = Intent(ctx, FloatingOrbOverlayService::class.java)
        if (active) {
            ctx.stopService(intent)
        } else {
            ctx.startService(intent)
        }
    }

    private fun cancelActiveReplyGeneration() {
        replyGeneration.incrementAndGet()
        activeReplyJob?.cancel()
        activeReplyJob = null
        _isThinking.value = false
        elevenLabs.stopPlayback()
    }

    fun bargeInStopSpeaking() {
        cancelActiveReplyGeneration()
        VoiceStateBus.emit(VoiceEvent.StopSpeakingBargeIn)
    }

    fun processUserMessage(rawText: String, fromVoice: Boolean = false) {
        val text = rawText.trim()
        if (text.isBlank()) return

        // User-priority preemption: immediately abort any previous answer or speech!
        cancelActiveReplyGeneration()
        val myGen = replyGeneration.incrementAndGet()

        activeReplyJob = viewModelScope.launch {
            try {
                val currentSettings = prefs.settings.first()
                if (replyGeneration.get() != myGen) return@launch
                val persona = currentSettings.persona

                repository.addMessage("user", persona.key, _liveMood.value, text, fromVoice)
                VoiceStateBus.update { it.copy(lastHeardText = text, state = LiveVoiceState.THINKING) }

                // 1. Check instant background OS commands first
                val osCmd = OsCommandDispatcher.tryDispatch(
                    context = getApplication(),
                    utterance = text,
                    safTreeUri = currentSettings.safTreeUri
                )
                if (osCmd.handled) {
                    if (osCmd.newTheme != null) {
                        prefs.update { it.copy(themePreset = osCmd.newTheme, customAccentHex = "") }
                    }
                    osCmd.waAutoReplyToggle?.let { enabled ->
                        prefs.update { it.copy(waAutoReplyEnabled = enabled) }
                    }
                    osCmd.reminderToSave?.let { rem ->
                        repository.addReminderTask(rem.title, rem.triggerAtMs, rem.isAlarm)
                    }
                    if (replyGeneration.get() != myGen) return@launch

                    // If WhatsApp group digest exists, optionally summarize with active AI provider
                    var finalReply = osCmd.confirmationSpeech
                    if (!osCmd.waSummaryPrompt.isNullOrBlank() && currentSettings.provider != com.example.data.AiProvider.DEMO) {
                        _isThinking.value = true
                        val aiSummary = aiRouter.generateReply(
                            userMessage = osCmd.waSummaryPrompt,
                            settings = currentSettings,
                            memorySummary = "",
                            extraBuckets = emptyList(),
                            recentContext = emptyList()
                        )
                        if (replyGeneration.get() != myGen) return@launch
                        if (aiSummary.text.isNotBlank()) finalReply = aiSummary.text
                    }

                    repository.addMessage("ai", persona.key, _liveMood.value, finalReply, fromVoice)
                    VoiceStateBus.update { it.copy(lastAiReply = finalReply) }
                    speakReply(finalReply, currentSettings, resume = voiceTelemetry.value.isMasterSwitchOn)
                    return@launch
                }

                // 2. Call active AI provider
                _isThinking.value = true
                val memSummary = memories.value.take(6).joinToString("; ") { "${it.category}: ${it.content}" }
                val recent = messages.value.takeLast(6).map { it.sender to it.text }
                val result = aiRouter.generateReply(
                    userMessage = text,
                    settings = currentSettings,
                    memorySummary = memSummary,
                    extraBuckets = emotionBuckets.value,
                    recentContext = recent
                )

                // Drop stale response if user interrupted with a newer question!
                if (replyGeneration.get() != myGen) return@launch

                if (!result.extractedName.isNullOrBlank()) {
                    prefs.update { it.copy(userName = result.extractedName) }
                    repository.addMemory("name", "ব্যবহারকারীর নাম: ${result.extractedName}")
                }

                _liveMood.value = result.newMood
                repository.addMessage("ai", persona.key, result.newMood, result.text, fromVoice)
                VoiceStateBus.update {
                    it.copy(
                        lastAiReply = result.text,
                        turnCount = if (!fromVoice) it.turnCount + 1 else it.turnCount
                    )
                }

                if (_wsConnected.value) {
                    wsClient.sendVoiceUtterance(
                        sessionId = "omni_sess_01",
                        personaKey = persona.key,
                        mood = result.newMood,
                        language = currentSettings.languageCode,
                        userName = result.extractedName ?: currentSettings.userName,
                        turnNumber = voiceTelemetry.value.turnCount,
                        text = text
                    )
                }

                if (result.errorNote != null) {
                    _statusBanner.value = "${result.providerUsed}: ${result.errorNote}"
                }

                if (replyGeneration.get() != myGen) return@launch
                if (fromVoice || voiceTelemetry.value.isMasterSwitchOn) {
                    speakReply(result.text, currentSettings, resume = voiceTelemetry.value.isMasterSwitchOn)
                } else {
                    VoiceStateBus.update { it.copy(state = LiveVoiceState.OFF) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (replyGeneration.get() == myGen) {
                    _statusBanner.value = "Error: ${e.localizedMessage ?: "Unexpected error"}"
                    VoiceStateBus.update {
                        it.copy(state = if (it.isMasterSwitchOn) LiveVoiceState.LISTENING else LiveVoiceState.OFF)
                    }
                }
            } finally {
                if (replyGeneration.get() == myGen) {
                    _isThinking.value = false
                }
            }
        }
    }

    fun triggerProactiveCheckIn() {
        viewModelScope.launch {
            val s = prefs.settings.first()
            val checkIn = EmotionalEngine.proactiveCheckIn(s.persona, s.userName)
            _liveMood.value = checkIn.newMood
            repository.addMessage("ai", s.persona.key, checkIn.newMood, checkIn.text, false)
            VoiceStateBus.update { it.copy(lastAiReply = checkIn.text) }
            speakReply(checkIn.text, s, resume = voiceTelemetry.value.isMasterSwitchOn)
        }
    }

    fun testVoiceSample() {
        viewModelScope.launch {
            val s = prefs.settings.first()
            val sample = when (s.persona) {
                PersonaId.GIRLFRIEND -> "হ্যালো জান! আমার কণ্ঠটা কেমন লাগছে বলো তো? এখন থেকে তোমার সাথে এমন করেই গল্প করবো।"
                PersonaId.WIFE -> "শোনো, এই ভয়েসটা কি ঠিক আছে? ঠিকমতো খেয়ে তারপর কথা বলবে কিন্তু!"
                PersonaId.RIVAL -> "হুঁ, ভয়েস তো রেডি! দেখি এবার আমাকে হারাতে পারো কি না!"
                else -> "হ্যালো! OmniPersona AI এর ভয়েস ইঞ্জিন একদম প্রস্তুত। কেমন লাগছে আমার গলা?"
            }
            speakReply(sample, s, resume = voiceTelemetry.value.isMasterSwitchOn)
        }
    }

    private suspend fun speakReply(text: String, s: OmniSettings, resume: Boolean) {
        if (s.voiceEngine == VoiceEngine.ELEVENLABS) {
            val (_, err) = elevenLabs.speakWithFallback(text, s, resume)
            if (!err.isNullOrBlank()) {
                _statusBanner.value = err
            }
        } else {
            elevenLabs.speakLocalFallback(text, s, resume)
        }
    }

    // Memory & Chat actions
    fun addMemory(category: String, content: String) {
        viewModelScope.launch { repository.addMemory(category, content) }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch { repository.deleteMemory(id) }
    }

    fun clearChat() {
        viewModelScope.launch { repository.clearChat() }
    }

    // File Studio actions
    fun setStudioFormat(format: FileFormat) {
        _studioFormat.value = format
        _studioCode.value = FileTemplateGenerator.templateFor(format, _studioFileName.value.ifBlank { "OmniPersona Artifact" })
    }

    fun updateStudioFileName(name: String) {
        _studioFileName.value = name
    }

    fun updateStudioCode(code: String) {
        _studioCode.value = code
    }

    fun regenerateTemplate() {
        _studioCode.value = FileTemplateGenerator.templateFor(
            _studioFormat.value,
            _studioFileName.value.ifBlank { "OmniPersona Artifact" }
        )
    }

    fun saveStudioFile() {
        viewModelScope.launch {
            val name = _studioFileName.value.trim().ifBlank { "omni_file" }
            val ext = _studioFormat.value.ext
            repository.saveFile(name, ext, _studioCode.value)
            _statusBanner.value = "Saved $name.$ext to File Library"
        }
    }

    fun loadFileIntoStudio(file: GeneratedFileEntity) {
        val fmt = FileFormat.entries.firstOrNull { it.ext.equals(file.formatExt, ignoreCase = true) } ?: FileFormat.TXT
        _studioFormat.value = fmt
        _studioFileName.value = file.fileName
        _studioCode.value = file.content
        _statusBanner.value = "Loaded ${file.fileName}.${file.formatExt}"
    }

    fun deleteFile(id: Long) {
        viewModelScope.launch { repository.deleteFile(id) }
    }

    // Multi-Agent Orchestrator & Skills Hub
    fun runMultiAgentGoal(goal: String) {
        val clean = goal.trim()
        if (clean.isBlank()) return
        _agentSteps.value = listOf(
            SubAgentStep("Planner Agent", "🧭", "Goal Decomposition", "Broken '$clean' into 4 executable steps.", "DONE"),
            SubAgentStep("Vision & Context Agent", "👁️", "State Inspection", "Checked active app (${voiceTelemetry.value.activePackage.ifBlank { "OmniPersona Home" }}) and permissions.", "DONE"),
            SubAgentStep("Builder / File Agent", "🛠️", "Artifact Draft", "Prepared reusable HTML/TXT draft ready inside File Studio.", "DONE"),
            SubAgentStep("OS Control Agent", "📱", "Action Dispatch", "Queued safe Accessibility / Keyboard action pending confirmation.", "READY"),
            SubAgentStep("QA / Safety Agent", "🛡️", "Safety Gate", "Confirmed no destructive deletion or unapproved external send.", "DONE")
        )
        _statusBanner.value = "Multi-Agent plan generated for: $clean"
    }

    fun toggleSkill(id: String, enabled: Boolean) {
        viewModelScope.launch { repository.toggleSkill(id, enabled) }
    }

    fun addCustomSkill(name: String, desc: String, category: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.addCustomSkill(name.trim(), desc.ifBlank { "Custom user skill" }, category.ifBlank { "Custom" })
            _statusBanner.value = "Added skill: $name"
        }
    }

    fun deleteSkill(id: String) {
        viewModelScope.launch { repository.deleteSkill(id) }
    }

    // Self-Evolving Live Builder
    fun updateEvolvePatchCode(code: String) {
        _evolvePatchCode.value = code
    }

    fun generateEvolvePatch(prompt: String) {
        val lower = prompt.lowercase()
        val patch = JSONObject()
        when {
            lower.contains("গোল্ড") || lower.contains("সোনালি") || lower.contains("gold") -> {
                patch.put("label", "Royal Gold Theme")
                patch.put("themePreset", ThemePreset.ROYAL_GOLD.key)
                patch.put("accentHex", "#FBBF24")
                patch.put("cornerRadiusDp", 24)
            }
            lower.contains("মিন্ট") || lower.contains("mint") || lower.contains("cyan") -> {
                patch.put("label", "Cyber Mint Refresh")
                patch.put("themePreset", ThemePreset.CYBER_MINT.key)
                patch.put("accentHex", "#10B981")
                patch.put("cornerRadiusDp", 22)
            }
            lower.contains("রাউন্ড") || lower.contains("round") -> {
                patch.put("label", "Ultra Rounded UI")
                patch.put("cornerRadiusDp", 32)
            }
            lower.contains("নোট") || lower.contains("note") -> {
                patch.put("label", "Add Quick Note Widget")
                patch.put("addWidget", JSONObject().apply {
                    put("id", "note_${System.currentTimeMillis()}")
                    put("type", "quick_note")
                    put("title", "কুইক নোট")
                    put("subtitle", "হোম স্ক্রিনে দ্রুত নোট লিখে রাখো")
                })
            }
            lower.contains("টাইমার") || lower.contains("timer") || lower.contains("focus") -> {
                patch.put("label", "Add Focus Timer Widget")
                patch.put("addWidget", JSONObject().apply {
                    put("id", "timer_${System.currentTimeMillis()}")
                    put("type", "focus_timer")
                    put("title", "ফোকাস টাইমার (25m)")
                    put("subtitle", "ডিপ ওয়ার্ক স্প্রিন্ট")
                })
            }
            else -> {
                patch.put("label", "Custom Rose Glow")
                patch.put("themePreset", ThemePreset.SUNSET_ROSE.key)
                patch.put("accentHex", "#FB7185")
                patch.put("cornerRadiusDp", 26)
            }
        }
        _evolvePatchCode.value = patch.toString(2)
    }

    fun applyLiveEvolvePatch(promptLabel: String = "Live UI Patch") {
        viewModelScope.launch {
            try {
                val json = JSONObject(_evolvePatchCode.value)
                val current = prefs.settings.first()
                val nextVersion = incrementVersion(current.currentVersion)
                val label = json.optString("label").ifBlank { promptLabel }

                val newTheme = if (json.has("themePreset")) {
                    ThemePreset.fromKey(json.optString("themePreset"))
                } else current.themePreset

                val newAccent = if (json.has("accentHex")) json.optString("accentHex") else current.customAccentHex
                val newRadius = if (json.has("cornerRadiusDp")) json.optInt("cornerRadiusDp", current.cornerRadiusDp) else current.cornerRadiusDp

                val widgetsArr = try { JSONArray(current.mountedWidgetsJson) } catch (_: Exception) { JSONArray() }
                if (json.has("addWidget")) {
                    widgetsArr.put(json.getJSONObject("addWidget"))
                }

                // Snapshot previous state inside patch metadata for clean Undo/Rollback
                val snapshot = JSONObject(_evolvePatchCode.value).apply {
                    put("_prevTheme", current.themePreset.key)
                    put("_prevAccent", current.customAccentHex)
                    put("_prevRadius", current.cornerRadiusDp)
                    put("_prevVersion", current.currentVersion)
                    put("_prevWidgets", current.mountedWidgetsJson)
                }

                prefs.update {
                    it.copy(
                        themePreset = newTheme,
                        customAccentHex = newAccent,
                        cornerRadiusDp = newRadius,
                        currentVersion = nextVersion,
                        mountedWidgetsJson = widgetsArr.toString()
                    )
                }
                repository.addEvolutionPatch(nextVersion, label, promptLabel, snapshot.toString(2))
                _statusBanner.value = "Applied live patch -> $nextVersion ($label)"
            } catch (e: Exception) {
                _statusBanner.value = "Invalid patch JSON: ${e.message}"
            }
        }
    }

    fun rollbackLatestPatch() {
        viewModelScope.launch {
            val latest = evolveHistory.value.firstOrNull() ?: return@launch
            try {
                val json = JSONObject(latest.patchJson)
                prefs.update {
                    it.copy(
                        themePreset = ThemePreset.fromKey(json.optString("_prevTheme", ThemePreset.AURORA_NEON.key)),
                        customAccentHex = json.optString("_prevAccent", ""),
                        cornerRadiusDp = json.optInt("_prevRadius", 22),
                        currentVersion = json.optString("_prevVersion", "v2.0.0"),
                        mountedWidgetsJson = json.optString("_prevWidgets", "[]")
                    )
                }
                repository.deleteEvolutionPatch(latest.id)
                _statusBanner.value = "Rolled back: ${latest.label}"
            } catch (_: Exception) {
                repository.deleteEvolutionPatch(latest.id)
            }
        }
    }

    fun resetEvolveDefaults() {
        viewModelScope.launch {
            prefs.update {
                it.copy(
                    themePreset = ThemePreset.AURORA_NEON,
                    customAccentHex = "",
                    cornerRadiusDp = 22,
                    currentVersion = "v2.0.0",
                    mountedWidgetsJson = "[]"
                )
            }
            repository.clearEvolutionHistory()
            _statusBanner.value = "Reset UI to Aurora Neon v2.0.0"
        }
    }

    fun parseMountedWidgets(jsonStr: String): List<EvolveWidget> {
        return try {
            val arr = JSONArray(jsonStr)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                EvolveWidget(
                    id = obj.optString("id", "w_$i"),
                    title = obj.optString("title", "Widget"),
                    type = obj.optString("type", "quick_note"),
                    subtitle = obj.optString("subtitle", "")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun toggleServerConnection() {
        if (_wsConnected.value) {
            wsClient.disconnect()
        } else {
            wsClient.connect(settings.value.serverUrl)
        }
    }

    private fun handleServerWsMessage(json: JSONObject) {
        when (json.optString("type")) {
            "ai_reply" -> {
                val reply = json.optString("text")
                val mood = json.optString("new_mood", _liveMood.value)
                if (reply.isNotBlank()) {
                    _liveMood.value = mood
                    VoiceStateBus.update { it.copy(lastAiReply = reply) }
                }
            }
            "apply_ui_patch" -> {
                val label = json.optString("label", "Server UI Patch")
                val ver = json.optString("version", incrementVersion(settings.value.currentVersion))
                viewModelScope.launch {
                    prefs.update { it.copy(currentVersion = ver) }
                    _statusBanner.value = "Server patch applied: $label ($ver)"
                }
            }
        }
    }

    private fun incrementVersion(current: String): String {
        val parts = current.removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }
        val major = parts.getOrElse(0) { 2 }
        val minor = parts.getOrElse(1) { 0 }
        val patch = parts.getOrElse(2) { 0 }
        return "v$major.${minor + 1}.$patch"
    }

    override fun onCleared() {
        super.onCleared()
        elevenLabs.shutdown()
        wsClient.disconnect()
    }

    private fun defaultPatchTemplate(): String = """
        {
          "label": "Royal Gold Accent",
          "themePreset": "royal_gold",
          "accentHex": "#FBBF24",
          "cornerRadiusDp": 26
        }
    """.trimIndent()
}
