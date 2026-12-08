package com.thivyanstudios.hark.di

import com.thivyanstudios.hark.audio.model.AudioEngineEvent
import com.thivyanstudios.hark.audio.processor.AudioProcessor
import com.thivyanstudios.hark.audio.processor.DefaultAudioProcessor
import com.thivyanstudios.hark.audio.stream.AudioStreamManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AudioModule {

    @Provides
    @Singleton
    fun provideAudioEvents(): MutableSharedFlow<AudioEngineEvent> {
        // Shared, so every listener (the service and Settings) sees every event; a Channel
        // would hand each one to a single listener. Each start reports both features, so
        // replaying the last two gives a listener that joins later the current support.
        return MutableSharedFlow(replay = 2, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    }

    @Provides
    @Singleton
    fun provideAudioProcessor(events: MutableSharedFlow<AudioEngineEvent>): AudioProcessor {
        return DefaultAudioProcessor(events)
    }

    @Provides
    @Singleton
    fun provideAudioStreamManager(audioProcessor: AudioProcessor): AudioStreamManager {
        return AudioStreamManager(audioProcessor)
    }
}
