package com.thivyanstudios.hark.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import com.thivyanstudios.hark.data.model.UserPreferences
import com.thivyanstudios.hark.di.IoDispatcher
import com.thivyanstudios.hark.util.Constants
import com.thivyanstudios.hark.util.HarkLog
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {

    private object PreferenceKeys {
        val HAPTIC_FEEDBACK_ENABLED = booleanPreferencesKey("haptic_feedback_enabled")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val ENABLE_BLUETOOTH_HEADSET_SUPPORT = booleanPreferencesKey("enable_bluetooth_headset_support")
        val MICROPHONE_GAIN = floatPreferencesKey("microphone_gain")
        val NOISE_SUPPRESSION_ENABLED = booleanPreferencesKey("noise_suppression_enabled")
        val DYNAMICS_PROCESSING_ENABLED = booleanPreferencesKey("dynamics_processing_enabled")
        val TREBLE_BOOST_ENABLED = booleanPreferencesKey("treble_boost_enabled")
        val BYPASS_BLUETOOTH_CHECKS = booleanPreferencesKey("bypass_bluetooth_checks")
        val TRANSCRIPT_MODE_ENABLED = booleanPreferencesKey("transcript_mode_enabled")
        // Stored key names still say "whisper" from the old engine; keep them so
        // existing users don't lose their saved settings.
        val STT_THREADS = androidx.datastore.preferences.core.intPreferencesKey("whisper_threads")
        val TRANSCRIPTION_FONT_SIZE = floatPreferencesKey("transcription_font_size")
        val GLASS_TRANSLUCENCY = floatPreferencesKey("glass_translucency")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val SELECTED_MODEL_ID = androidx.datastore.preferences.core.stringPreferencesKey("selected_model_id")
    }

    val userPreferencesFlow: Flow<UserPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                HarkLog.e(TAG, "Error reading preferences", exception)
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            UserPreferences(
                hapticFeedbackEnabled = preferences[PreferenceKeys.HAPTIC_FEEDBACK_ENABLED] ?: false,
                keepScreenOn = preferences[PreferenceKeys.KEEP_SCREEN_ON] ?: false,
                enableBluetoothHeadsetSupport = preferences[PreferenceKeys.ENABLE_BLUETOOTH_HEADSET_SUPPORT] ?: false,
                microphoneGain = preferences[PreferenceKeys.MICROPHONE_GAIN] ?: Constants.Preferences.DEFAULT_GAIN,
                noiseSuppressionEnabled = preferences[PreferenceKeys.NOISE_SUPPRESSION_ENABLED] ?: false,
                // Limiter defaults to ON: protects hearing from sudden loud sounds
                dynamicsProcessingEnabled = preferences[PreferenceKeys.DYNAMICS_PROCESSING_ENABLED] ?: true,
                trebleBoostEnabled = preferences[PreferenceKeys.TREBLE_BOOST_ENABLED] ?: false,
                bypassBluetoothChecks = preferences[PreferenceKeys.BYPASS_BLUETOOTH_CHECKS] ?: false,
                transcriptModeEnabled = preferences[PreferenceKeys.TRANSCRIPT_MODE_ENABLED] ?: false,
                sttThreads = preferences[PreferenceKeys.STT_THREADS] ?: 4,
                transcriptionFontSize = preferences[PreferenceKeys.TRANSCRIPTION_FONT_SIZE] ?: 22f,
                glassTranslucency = preferences[PreferenceKeys.GLASS_TRANSLUCENCY] ?: 1f,
                // People updating from before the guide existed already have saved settings,
                // so they skip it; only a brand-new install (nothing saved yet) sees it. Once
                // the guide appears it's recorded as not finished (markOnboardingStarted), so
                // changing a setting inside the guide can't end it early.
                onboardingCompleted = preferences[PreferenceKeys.ONBOARDING_COMPLETED]
                    ?: preferences.asMap().isNotEmpty(),
                selectedModelId = preferences[PreferenceKeys.SELECTED_MODEL_ID] ?: "zipformer-en-streaming"
            )
        }
        .flowOn(ioDispatcher)

    suspend fun setHapticFeedbackEnabled(isEnabled: Boolean) = update {
        it[PreferenceKeys.HAPTIC_FEEDBACK_ENABLED] = isEnabled
    }

    suspend fun setKeepScreenOn(isEnabled: Boolean) = update {
        it[PreferenceKeys.KEEP_SCREEN_ON] = isEnabled
    }

    suspend fun setEnableBluetoothHeadsetSupport(isEnabled: Boolean) = update {
        it[PreferenceKeys.ENABLE_BLUETOOTH_HEADSET_SUPPORT] = isEnabled
    }

    suspend fun setMicrophoneGain(gain: Float) = update {
        it[PreferenceKeys.MICROPHONE_GAIN] = gain
    }

    suspend fun setNoiseSuppressionEnabled(isEnabled: Boolean) = update {
        it[PreferenceKeys.NOISE_SUPPRESSION_ENABLED] = isEnabled
    }
    
    suspend fun setDynamicsProcessingEnabled(isEnabled: Boolean) = update {
        it[PreferenceKeys.DYNAMICS_PROCESSING_ENABLED] = isEnabled
    }

    suspend fun setTrebleBoostEnabled(isEnabled: Boolean) = update {
        it[PreferenceKeys.TREBLE_BOOST_ENABLED] = isEnabled
    }

    suspend fun setBypassBluetoothChecks(isEnabled: Boolean) = update {
        it[PreferenceKeys.BYPASS_BLUETOOTH_CHECKS] = isEnabled
    }

    suspend fun setTranscriptModeEnabled(isEnabled: Boolean) = update {
        it[PreferenceKeys.TRANSCRIPT_MODE_ENABLED] = isEnabled
    }

    suspend fun setSttThreads(threads: Int) = update {
        it[PreferenceKeys.STT_THREADS] = threads
    }




    suspend fun setTranscriptionFontSize(size: Float) = update {
        it[PreferenceKeys.TRANSCRIPTION_FONT_SIZE] = size
    }

    suspend fun setOnboardingCompleted(completed: Boolean) = update {
        it[PreferenceKeys.ONBOARDING_COMPLETED] = completed
    }

    /** The guide is on screen: record it as not finished yet (only if nothing's recorded). */
    suspend fun markOnboardingStarted() = update {
        if (it[PreferenceKeys.ONBOARDING_COMPLETED] == null) it[PreferenceKeys.ONBOARDING_COMPLETED] = false
    }

    suspend fun setGlassTranslucency(value: Float) = update {
        it[PreferenceKeys.GLASS_TRANSLUCENCY] = value.coerceIn(0f, 1f)
    }

    suspend fun setSelectedModelId(id: String) = update {
        it[PreferenceKeys.SELECTED_MODEL_ID] = id
    }

    private suspend fun update(action: (MutablePreferences) -> Unit) {
        try {
            dataStore.edit { action(it) }
        } catch (e: Exception) {
            HarkLog.e(TAG, "Failed to update preferences", e)
        }
    }

    companion object {
        private const val TAG = "UserPreferencesRepository"
    }
}
