package com.thivyanstudios.hark.ui.viewmodel

import android.Manifest
import androidx.annotation.RequiresPermission
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thivyanstudios.hark.audio.AudioEngine
import com.thivyanstudios.hark.data.UserPreferencesRepository
import com.thivyanstudios.hark.data.STTModelManager
import com.thivyanstudios.hark.service.AudioServiceManager
import com.thivyanstudios.hark.ui.MainUiState
import com.thivyanstudios.hark.util.Constants
import com.thivyanstudios.hark.util.HarkLog
import dagger.hilt.android.lifecycle.HiltViewModel
import com.thivyanstudios.hark.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MainViewModel @Inject constructor(
    private val audioServiceManager: AudioServiceManager,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val transcriptionRepository: com.thivyanstudios.hark.data.TranscriptionRepository,
    private val sttModelManager: STTModelManager,
    private val audioEngine: AudioEngine,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val _snackbarChannel = Channel<String>()
    val snackbarEvents = _snackbarChannel.receiveAsFlow()

    private val _arePermissionsHandled = MutableStateFlow(false)

    init {
        // QC: Listen for errors from the audio engine and bridge them to snackbars
        audioEngine.errorEvents
            .onEach { message ->
                HarkLog.e("MainViewModel", "AudioEngine error: $message")
                _snackbarChannel.send(message)
            }
            .launchIn(viewModelScope)
    }

    // Checked on disk only when a model is downloaded or deleted, not on every UI update
    private val isModelAvailable: Flow<Boolean> = sttModelManager.modelStoreUpdateTrigger
        .map { sttModelManager.availableModels.any(sttModelManager::isModelDownloaded) }
        .distinctUntilChanged()
        .flowOn(ioDispatcher)

    // Everything that doesn't come from the streaming service
    private val appState: Flow<MainUiState> = combine(
        userPreferencesRepository.userPreferencesFlow,
        transcriptionRepository.allTranscriptions,
        isModelAvailable,
        _arePermissionsHandled,
    ) { prefs, history, modelAvailable, permissionsHandled ->
        MainUiState(
            hapticFeedbackEnabled = prefs.hapticFeedbackEnabled,
            keepScreenOn = prefs.keepScreenOn,
            bypassBluetoothChecks = prefs.bypassBluetoothChecks,
            transcriptModeEnabled = prefs.transcriptModeEnabled,
            isLoading = false,
            isModelAvailable = modelAvailable,
            history = history,
            arePermissionsHandled = permissionsHandled,
            showOnboarding = !prefs.onboardingCompleted,
        )
    }

    val uiState: StateFlow<MainUiState> = audioServiceManager.service
        .flatMapLatest { service ->
            if (service == null) {
                appState
            } else {
                combine(
                    appState,
                    service.isStreaming,
                    service.hearingAidConnected,
                    service.transcription,
                ) { base, isStreaming, hearingAidConnected, transcription ->
                    base.copy(
                        isStreaming = isStreaming,
                        hearingAidConnected = hearingAidConnected,
                        transcription = transcription,
                    )
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(Constants.Preferences.TIMEOUT_MILLIS),
            initialValue = MainUiState(isLoading = true)
        )

    @RequiresPermission(allOf = [Manifest.permission.RECORD_AUDIO, Manifest.permission.BLUETOOTH_CONNECT])
    fun toggleStreaming(connectHearingAidMessage: String) {
        val service = audioServiceManager.service.value
        if (service != null) {
            if (service.isStreaming.value) {
                HarkLog.i("MainViewModel", "Requesting to stop streaming")
                service.stopStreaming()
            } else {
                // Check if we should bypass bluetooth connection checks
                val shouldBypass = uiState.value.bypassBluetoothChecks || uiState.value.transcriptModeEnabled
                
                if (shouldBypass || service.hearingAidConnected.value) {
                    HarkLog.i("MainViewModel", "Requesting to start streaming (bypass=$shouldBypass)")
                    service.startStreaming()
                } else {
                    HarkLog.w("MainViewModel", "Streaming requested but hearing aid not connected")
                    viewModelScope.launch {
                        _snackbarChannel.send(connectHearingAidMessage)
                    }
                }
            }
        } else {
            HarkLog.e("MainViewModel", "Toggle streaming failed: Service is null")
        }
    }

    fun showPermissionsRequiredMessage(message: String) {
        HarkLog.w("MainViewModel", "Showing permissions required message")
        viewModelScope.launch {
            _snackbarChannel.send(message)
        }
    }

    fun clearTranscription() {
        val currentText = uiState.value.transcription
        if (currentText.isNotBlank()) {
            viewModelScope.launch {
                transcriptionRepository.insert(currentText)
            }
        }
        audioServiceManager.service.value?.clearTranscription()
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch {
            transcriptionRepository.delete(id)
        }
    }

    fun updateHistoryItem(id: Long, text: String) {
        viewModelScope.launch {
            transcriptionRepository.update(id, text)
        }
    }

    fun deleteAllHistory() {
        viewModelScope.launch {
            transcriptionRepository.deleteAll()
        }
    }

    /** The welcome guide just appeared. */
    fun onboardingShown() {
        viewModelScope.launch {
            userPreferencesRepository.markOnboardingStarted()
        }
    }

    /** The welcome guide was finished or skipped: don't show it again. */
    fun completeOnboarding() {
        viewModelScope.launch {
            userPreferencesRepository.setOnboardingCompleted(true)
        }
    }

    fun setPermissionsHandled(handled: Boolean) {
        _arePermissionsHandled.value = handled
    }

    private fun <T> kotlinx.coroutines.flow.Flow<T>.launchIn(scope: kotlinx.coroutines.CoroutineScope) {
        scope.launch {
            this@launchIn.collect {}
        }
    }
}
