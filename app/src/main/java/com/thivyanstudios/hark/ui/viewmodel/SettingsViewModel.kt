package com.thivyanstudios.hark.ui.viewmodel

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import androidx.core.content.FileProvider
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thivyanstudios.hark.BuildConfig
import com.thivyanstudios.hark.R
import com.thivyanstudios.hark.audio.AudioEngine
import com.thivyanstudios.hark.audio.model.AudioEngineEvent
import com.thivyanstudios.hark.data.TranscriptionRepository
import com.thivyanstudios.hark.data.UserPreferencesRepository
import com.thivyanstudios.hark.data.STTModelManager
import com.thivyanstudios.hark.di.IoDispatcher
import com.thivyanstudios.hark.util.HarkLog
import com.thivyanstudios.hark.util.SystemSettingsProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
@SuppressLint("MissingPermission")
class SettingsViewModel @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
    private val sttModelManager: STTModelManager,
    private val audioEngine: AudioEngine,
    private val application: Application,
    private val systemSettingsProvider: SystemSettingsProvider,
    private val transcriptionRepository: TranscriptionRepository,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : ViewModel(), DefaultLifecycleObserver {

    private val _versionName = MutableStateFlow("")
    private val _isNoiseSuppressionSupported = MutableStateFlow(true)
    private val _isDynamicsProcessingSupported = MutableStateFlow(true)
    private val _isDeveloperOptionsEnabled = MutableStateFlow(false)
    private val _refreshBatteryTrigger = MutableStateFlow(System.currentTimeMillis())
    private var activeModelIdAtStart: String? = null

    private val devSettingsObserver by lazy {
        object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                updateDeveloperOptionsStatus()
            }
        }
    }

    init {
        viewModelScope.launch(ioDispatcher) {
            _versionName.value = try {
                val packageInfo = application.packageManager.getPackageInfo(application.packageName, 0)
                val currentVersionName = packageInfo.versionName
                val buildStatus = BuildConfig.BUILD_STATUS
                application.getString(
                    R.string.version_text,
                    buildStatus,
                    currentVersionName
                )
            } catch (e: PackageManager.NameNotFoundException) {
                e.printStackTrace()
                application.getString(R.string.version_not_found)
            }
            
            updateDeveloperOptionsStatus()
            
            // Capture the model ID currently in preferences as the "active" one for this session
            activeModelIdAtStart = userPreferencesRepository.userPreferencesFlow.first().selectedModelId
        }

        // Only register if we're not in a unit test environment
        if (Looper.myLooper() != null) {
           try {
               application.contentResolver.registerContentObserver(
                   systemSettingsProvider.developmentSettingsUri,
                   false,
                   devSettingsObserver
               )
           } catch (e: Exception) {
               HarkLog.w("SettingsViewModel", "Failed to register content observer")
           }
        }

        // Listen for audio engine events to update feature support
        audioEngine.events
            .onEach { event ->
                when (event) {
                    is AudioEngineEvent.NoiseSuppressorAvailability -> {
                        _isNoiseSuppressionSupported.value = event.isAvailable
                    }
                    is AudioEngineEvent.DynamicsProcessingAvailability -> {
                        _isDynamicsProcessingSupported.value = event.isAvailable
                    }
                }
            }
            .launchIn(viewModelScope)
    }

    private fun updateDeveloperOptionsStatus() {
        val isEnabled = systemSettingsProvider.isDeveloperOptionsEnabled()
        _isDeveloperOptionsEnabled.value = isEnabled
        
        // If developer options are disabled, switch the bypass check preference off. Only if it's
        // on: saving anything on a new install makes it look like an existing one, and the
        // welcome guide is then skipped (see onboardingCompleted in UserPreferencesRepository).
        if (!isEnabled) {
            viewModelScope.launch(ioDispatcher) {
                if (userPreferencesRepository.userPreferencesFlow.first().bypassBluetoothChecks) {
                    userPreferencesRepository.setBypassBluetoothChecks(false)
                }
            }
        }
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        userPreferencesRepository.userPreferencesFlow,
        _versionName,
        _isNoiseSuppressionSupported,
        _isDynamicsProcessingSupported,
        _isDeveloperOptionsEnabled,
        sttModelManager.downloadProgress,
        sttModelManager.modelStoreUpdateTrigger,
        _refreshBatteryTrigger
    ) { args ->
        val prefs = args[0] as com.thivyanstudios.hark.data.model.UserPreferences
        val version = args[1] as String
        val nsSupported = args[2] as Boolean
        val dpSupported = args[3] as Boolean
        val devEnabled = args[4] as Boolean
        val progress = args[5] as Map<String, Float>
        // args[6] is the model trigger
        // args[7] is the battery refresh trigger

        val downloadedIds = sttModelManager.availableModels
            .filter { sttModelManager.isModelDownloaded(it) }
            .map { it.id }
            .toSet()

        val isBatteryOptimizationIgnored = (application.getSystemService(Context.POWER_SERVICE) as PowerManager)
            .isIgnoringBatteryOptimizations(application.packageName)

        SettingsUiState(
            isLoaded = true,
            versionName = version,
            hapticFeedbackEnabled = prefs.hapticFeedbackEnabled,
            keepScreenOn = prefs.keepScreenOn,
            enableBluetoothHeadsetSupport = prefs.enableBluetoothHeadsetSupport,
            microphoneGain = prefs.microphoneGain,
            noiseSuppressionEnabled = prefs.noiseSuppressionEnabled,
            dynamicsProcessingEnabled = prefs.dynamicsProcessingEnabled,
            trebleBoostEnabled = prefs.trebleBoostEnabled,
            bypassBluetoothChecks = prefs.bypassBluetoothChecks,
            transcriptModeEnabled = prefs.transcriptModeEnabled,
            sttThreads = prefs.sttThreads,
            transcriptionFontSize = prefs.transcriptionFontSize,
            glassTranslucency = prefs.glassTranslucency,
            selectedModelId = prefs.selectedModelId,
            availableModels = sttModelManager.availableModels,
            downloadedModelIds = downloadedIds,
            downloadProgress = progress,
            isNoiseSuppressionSupported = nsSupported,
            isDynamicsProcessingSupported = dpSupported,
            isDeveloperOptionsEnabled = devEnabled,
            isBatteryOptimizationIgnored = isBatteryOptimizationIgnored
        )
    }
    .stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = SettingsUiState()
    )

    // --- Settings: each one saves straight to the repository ---

    fun setHapticFeedbackEnabled(isEnabled: Boolean) = save { setHapticFeedbackEnabled(isEnabled) }
    fun setKeepScreenOn(isEnabled: Boolean) = save { setKeepScreenOn(isEnabled) }
    fun setEnableBluetoothHeadsetSupport(isEnabled: Boolean) = save { setEnableBluetoothHeadsetSupport(isEnabled) }
    fun setMicrophoneGain(gain: Float) = save { setMicrophoneGain(gain) }
    fun setNoiseSuppressionEnabled(isEnabled: Boolean) = save { setNoiseSuppressionEnabled(isEnabled) }
    fun setDynamicsProcessingEnabled(isEnabled: Boolean) = save { setDynamicsProcessingEnabled(isEnabled) }
    fun setTrebleBoostEnabled(isEnabled: Boolean) = save { setTrebleBoostEnabled(isEnabled) }
    fun setBypassBluetoothChecks(isEnabled: Boolean) = save { setBypassBluetoothChecks(isEnabled) }
    fun setTranscriptModeEnabled(isEnabled: Boolean) = save { setTranscriptModeEnabled(isEnabled) }
    fun setSttThreads(threads: Int) = save { setSttThreads(threads) }
    fun setTranscriptionFontSize(size: Float) = save { setTranscriptionFontSize(size) }
    fun setGlassTranslucency(value: Float) = save { setGlassTranslucency(value) }
    fun setSelectedModel(modelId: String) = save { setSelectedModelId(modelId) }

    private fun save(change: suspend UserPreferencesRepository.() -> Unit) {
        viewModelScope.launch(ioDispatcher) { userPreferencesRepository.change() }
    }

    fun downloadModel(modelId: String) {
        val model = sttModelManager.availableModels.find { it.id == modelId } ?: return
        viewModelScope.launch {
            // Say so when it fails (most often no internet). Otherwise the progress bar just
            // vanishes and the button looks as if the tap was ignored.
            if (!sttModelManager.downloadModel(model)) {
                audioEngine.sendError(application.getString(R.string.error_model_download_failed))
            }
        }
    }

    fun deleteModel(modelId: String) {
        viewModelScope.launch(ioDispatcher) {
            sttModelManager.deleteModel(modelId)
            // If the deleted model was the selected one, revert to base
            val prefs = userPreferencesRepository.userPreferencesFlow.first()
            if (prefs.selectedModelId == modelId) {
                userPreferencesRepository.setSelectedModelId("zipformer-en-streaming")
            }
        }
    }

    override fun onResume(owner: LifecycleOwner) {
        super.onResume(owner)
        _refreshBatteryTrigger.value = System.currentTimeMillis()
    }

    /** Debug builds only: adds sample transcripts to History, then reports how many. */
    fun addSampleTranscripts(onAdded: (Int) -> Unit) {
        if (!BuildConfig.DEBUG) return
        viewModelScope.launch {
            val count = kotlinx.coroutines.withContext(ioDispatcher) { transcriptionRepository.addSamples() }
            onAdded(count)
        }
    }

    fun generateAndShareLog() {
        val logFile = HarkLog.getLogFile() ?: return
        
        val contentUri = FileProvider.getUriForFile(
            application,
            "${application.packageName}.fileprovider",
            logFile
        )

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, contentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        
        val chooser = Intent.createChooser(intent, application.getString(R.string.share_log_title))
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        application.startActivity(chooser)
    }

    override fun onCleared() {
        try {
            application.contentResolver.unregisterContentObserver(devSettingsObserver)
        } catch (e: Exception) {
            // Ignored
        }
    }
}
