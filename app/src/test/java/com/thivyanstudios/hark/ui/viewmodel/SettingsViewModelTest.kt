package com.thivyanstudios.hark.ui.viewmodel

import android.app.Application
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import app.cash.turbine.test
import com.thivyanstudios.hark.audio.AudioEngine
import com.thivyanstudios.hark.audio.model.AudioEngineEvent
import com.thivyanstudios.hark.data.STTModelManager
import com.thivyanstudios.hark.data.TranscriptionRepository
import com.thivyanstudios.hark.data.UserPreferencesRepository
import com.thivyanstudios.hark.data.model.UserPreferences
import com.thivyanstudios.hark.util.SystemSettingsProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.ArgumentMatchers.anyString
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    private lateinit var userPreferencesRepository: UserPreferencesRepository
    private lateinit var sttModelManager: STTModelManager
    private lateinit var audioEngine: AudioEngine
    private lateinit var application: Application
    private lateinit var systemSettingsProvider: SystemSettingsProvider
    private val transcriptionRepository: TranscriptionRepository = mock()
    private lateinit var contentResolver: ContentResolver
    private lateinit var powerManager: PowerManager
    private lateinit var viewModel: SettingsViewModel

    private val prefsFlow = MutableStateFlow(UserPreferences())
    private val audioEngineEvents = MutableSharedFlow<AudioEngineEvent>(replay = 2)

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)

        userPreferencesRepository = mock {
            on { userPreferencesFlow } doReturn prefsFlow
        }
        sttModelManager = mock {
            on { downloadProgress } doReturn MutableStateFlow(emptyMap())
            on { modelStoreUpdateTrigger } doReturn MutableStateFlow(0L)
            on { availableModels } doReturn emptyList()
        }
        audioEngine = mock {
            on { events } doReturn audioEngineEvents
        }
        
        systemSettingsProvider = mock {
            on { developmentSettingsUri } doReturn Uri.parse("content://settings/global/development_settings_enabled")
            on { isDeveloperOptionsEnabled() } doReturn true
        }
        
        contentResolver = mock()
        powerManager = mock {
            on { isIgnoringBatteryOptimizations(anyString()) } doReturn true
        }
        val packageManager = mock<PackageManager>()
        val packageInfo = PackageInfo().apply { versionName = "1.0.0" }
        whenever(packageManager.getPackageInfo(anyString(), anyInt())).thenReturn(packageInfo)
        
        application = mock {
            on { packageName } doReturn "com.thivyanstudios.hark"
            on { getPackageManager() } doReturn packageManager
            on { getContentResolver() } doReturn contentResolver
            on { getSystemService(Context.POWER_SERVICE) } doReturn powerManager
            on { getString(anyInt(), anyString(), anyString()) } doReturn "Release-Candidate 1.0.0"
        }

        viewModel = SettingsViewModel(
            userPreferencesRepository, 
            sttModelManager,
            audioEngine,
            application, 
            systemSettingsProvider,
            transcriptionRepository,
            testDispatcher
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `uiState initially reflects user preferences`() = runTest {
        viewModel.uiState.test {
            val item = awaitItem()
            assertEquals(false, item.hapticFeedbackEnabled)
        }
    }

    @Test
    fun `preference setter methods call repository correctly`() = runTest {
        viewModel.setHapticFeedbackEnabled(true)
        verify(userPreferencesRepository).setHapticFeedbackEnabled(true)

        viewModel.setMicrophoneGain(1.5f)
        verify(userPreferencesRepository).setMicrophoneGain(1.5f)
    }

    @Test
    fun `disabling developer options forces bypassBluetoothChecks to false`() = runTest {
        prefsFlow.value = UserPreferences(bypassBluetoothChecks = true)
        whenever(systemSettingsProvider.isDeveloperOptionsEnabled()).thenReturn(false)
        
        SettingsViewModel(
            userPreferencesRepository, 
            sttModelManager,
            audioEngine,
            application, 
            systemSettingsProvider,
            transcriptionRepository,
            testDispatcher
        )
        
        verify(userPreferencesRepository).setBypassBluetoothChecks(false)
    }

    // Saving anything at launch would make a new install skip the welcome guide
    @Test
    fun `nothing is saved at launch when bypassBluetoothChecks is already off`() = runTest {
        whenever(systemSettingsProvider.isDeveloperOptionsEnabled()).thenReturn(false)
        
        SettingsViewModel(
            userPreferencesRepository, 
            sttModelManager,
            audioEngine,
            application, 
            systemSettingsProvider,
            transcriptionRepository,
            testDispatcher
        )
        
        verify(userPreferencesRepository, never()).setBypassBluetoothChecks(any())
    }

    @Test
    fun `audio engine events update support flags in uiState`() = runTest {
        viewModel.uiState.test {
            awaitItem() // initial
            
            audioEngineEvents.emit(AudioEngineEvent.NoiseSuppressorAvailability(false))
            assertEquals(false, awaitItem().isNoiseSuppressionSupported)

            audioEngineEvents.emit(AudioEngineEvent.DynamicsProcessingAvailability(false))
            assertEquals(false, awaitItem().isDynamicsProcessingSupported)
        }
    }
}
