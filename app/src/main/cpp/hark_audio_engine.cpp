#include "hark_audio_engine.h"
#include <android/log.h>
#include <algorithm>
#include <chrono>
#include <cmath>
#include <oboe/FifoBuffer.h>

#define TAG "HarkAudioEngine"

HarkAudioEngine::HarkAudioEngine() = default;

HarkAudioEngine::~HarkAudioEngine() {
    stop();
}

bool HarkAudioEngine::start(int32_t sampleRate, int32_t framesPerBurst, int32_t inputDeviceId) {
    mShouldBeStreaming.store(false, std::memory_order_release);
    joinRestartThread();

    std::lock_guard<std::mutex> lock(mStreamLock);
    mSampleRate = sampleRate;
    mFramesPerBurst = framesPerBurst;
    mInputDeviceId = inputDeviceId;

    bool success = openStreamsLocked();
    mShouldBeStreaming.store(success, std::memory_order_release);
    return success;
}

bool HarkAudioEngine::openStreamsLocked() {
    closeStreams();

    // Reset processing states
    mEnvelope = 0.0f;
    mPrevInput = 0.0f;
    mPrevOutput = 0.0f;
    mIsBuffering = true;
    // The engine is reused from one session to the next, so the captions' level control
    // starts from scratch each time too
    mAgcEnvelope = 0.0005f;
    mAgcGain = 1.0f;

    uint32_t fifoCapacity = std::max(static_cast<uint32_t>(mFramesPerBurst) * 16, static_cast<uint32_t>(4096));
    mFifoBuffer = std::make_unique<oboe::FifoBuffer>(sizeof(float), fifoCapacity);

    // Sherpa-ONNX resamples to 16kHz itself, so we buffer at the hardware rate.
    // Buffer for 10 seconds of audio at the hardware sample rate.
    mTranscriptionFifo = std::make_unique<oboe::FifoBuffer>(sizeof(float), mSampleRate * 10);

    // Treble boost: high-shelf filter, +8dB @ 3kHz, computed for the current sample rate
    updateTrebleBoostCoefficients(mSampleRate);

    oboe::AudioStreamBuilder inBuilder;
    inBuilder.setDirection(oboe::Direction::Input)
            ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
            ->setSharingMode(oboe::SharingMode::Shared) // Use Shared for better compatibility
            ->setFormat(oboe::AudioFormat::Float)
            ->setChannelCount(oboe::ChannelCount::Mono)
            ->setSampleRate(mSampleRate)
            // VoiceRecognition: Android's mic mode tuned for speech-to-text. Unlike
            // VoiceCommunication (phone-call mode) it skips call-style echo cancellation and
            // heavy processing, which on some devices (e.g. Galaxy Tab S9 FE) left speech
            // around -65 dBFS. Noise suppression is still applied separately when enabled.
            ->setInputPreset(oboe::InputPreset::VoiceRecognition)
            // Guarantee the mic delivers exactly mSampleRate. The playback path copies mic
            // samples straight to the output, and Sherpa is told this rate, so a mismatch
            // would pitch-shift the hearing-aid audio and garble captions. When the device
            // already runs at this rate (the usual case) no conversion actually happens.
            ->setSampleRateConversionQuality(oboe::SampleRateConversionQuality::Medium)
            // The phone's own mic while a headset with a mic is plugged in (see AudioEngine.kt)
            ->setDeviceId(mInputDeviceId)
            ->setDataCallback(this)
            ->setErrorCallback(this);

    oboe::Result result = inBuilder.openStream(mInStream);
    if (result != oboe::Result::OK && mInputDeviceId != oboe::kUnspecified) {
        __android_log_print(ANDROID_LOG_WARN, TAG, "Could not open mic %d (%s), using Android's choice",
                mInputDeviceId, oboe::convertToText(result));
        inBuilder.setDeviceId(oboe::kUnspecified);
        result = inBuilder.openStream(mInStream);
    }
    if (result != oboe::Result::OK) {
        __android_log_print(ANDROID_LOG_ERROR, TAG, "Error opening input stream: %s", oboe::convertToText(result));
        return false;
    }

    oboe::AudioStreamBuilder outBuilder;
    outBuilder.setDirection(oboe::Direction::Output)
            ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
            ->setSharingMode(oboe::SharingMode::Shared) // Use Shared for better compatibility
            ->setFormat(oboe::AudioFormat::Float)
            ->setChannelCount(oboe::ChannelCount::Mono)
            ->setSampleRate(mSampleRate)
            ->setSampleRateConversionQuality(oboe::SampleRateConversionQuality::Medium)
            ->setDataCallback(this)
            ->setErrorCallback(this);

    result = outBuilder.openStream(mOutStream);
    if (result != oboe::Result::OK) {
        __android_log_print(ANDROID_LOG_ERROR, TAG, "Error opening output stream: %s", oboe::convertToText(result));
        closeStreams();
        return false;
    }

    __android_log_print(ANDROID_LOG_INFO, TAG, "Streams open: requested %d Hz, mic %d Hz (device %d), output %d Hz (device %d)",
            mSampleRate, mInStream->getSampleRate(), mInStream->getDeviceId(),
            mOutStream->getSampleRate(), mOutStream->getDeviceId());

    mOutStream->setBufferSizeInFrames(mFramesPerBurst * 2);
    mInStream->requestStart();
    mOutStream->requestStart();

    return true;
}

void HarkAudioEngine::stop() {
    mShouldBeStreaming.store(false, std::memory_order_release);
    joinRestartThread();
    std::lock_guard<std::mutex> lock(mStreamLock);
    closeStreams();
}

void HarkAudioEngine::joinRestartThread() {
    std::lock_guard<std::mutex> lock(mRestartThreadLock);
    if (mRestartThread.joinable()) {
        mRestartThread.join();
    }
}

void HarkAudioEngine::closeStreams() {
    if (mOutStream) { mOutStream->stop(); mOutStream->close(); mOutStream.reset(); }
    if (mInStream) { mInStream->stop(); mInStream->close(); mInStream.reset(); }
    mTranscriptionFifo.reset();
    mFifoBuffer.reset();
    mTranscriptionLevel.store(0.0f, std::memory_order_release);
}

int32_t HarkAudioEngine::readTranscriptionData(float *target, int32_t numFrames) {
    // Called from a JVM thread; the restart thread may swap the FIFO under us
    std::lock_guard<std::mutex> lock(mStreamLock);
    if (!mTranscriptionFifo) return 0;
    return mTranscriptionFifo->read(target, numFrames);
}

float HarkAudioEngine::getTranscriptionLevel() {
    return mTranscriptionLevel.load(std::memory_order_acquire);
}

void HarkAudioEngine::consumeLevelStats(float *out) {
    out[0] = mStatRawPeak.exchange(0.0f);
    out[1] = mStatRawSumSq.exchange(0.0f);
    out[2] = mStatBoostPeak.exchange(0.0f);
    out[3] = mStatBoostSumSq.exchange(0.0f);
    out[4] = static_cast<float>(mStatOverFullScale.exchange(0));
    out[5] = static_cast<float>(mStatTotal.exchange(0));
}

int32_t HarkAudioEngine::getInputSampleRate() {
    std::lock_guard<std::mutex> lock(mStreamLock);
    return mInStream ? mInStream->getSampleRate() : mSampleRate;
}

int32_t HarkAudioEngine::getSessionId() {
    std::lock_guard<std::mutex> lock(mStreamLock);
    if (mInStream) {
        return mInStream->getSessionId();
    }
    return -1;
}

void HarkAudioEngine::setMicrophoneGain(float gain) { mGain.store(gain, std::memory_order_release); }
void HarkAudioEngine::setNoiseSuppressionEnabled(bool enabled) {
    mIsNoiseSuppressionEnabled.store(enabled, std::memory_order_release);
}
void HarkAudioEngine::setDynamicsProcessingEnabled(bool enabled) {
    mIsDynamicsProcessingEnabled.store(enabled, std::memory_order_release);
}
void HarkAudioEngine::setTranscriptModeEnabled(bool enabled) {
    mIsTranscriptModeEnabled.store(enabled, std::memory_order_release);
}
void HarkAudioEngine::setTrebleBoostEnabled(bool enabled) {
    mIsTrebleBoostEnabled.store(enabled, std::memory_order_release);
}

oboe::DataCallbackResult HarkAudioEngine::onAudioReady(
        oboe::AudioStream *audioStream,
        void *audioData,
        int32_t numFrames) {

    if (audioStream->getDirection() == oboe::Direction::Input) {
        mFifoBuffer->write(audioData, numFrames);

        float currentGain = mGain.load(std::memory_order_acquire);
        auto *inputData = static_cast<const float*>(audioData);
        int32_t framesToProcess = std::min(numFrames, kMaxFrames);

        // --- Raw mic level for this block ---
        float rawSumSq = 0.0f, rawPeak = 0.0f;
        for (int i = 0; i < framesToProcess; ++i) {
            float raw = inputData[i];
            rawSumSq += raw * raw;
            rawPeak = std::max(rawPeak, std::abs(raw));
        }
        float rawRms = std::sqrt(rawSumSq / static_cast<float>(std::max(framesToProcess, 1)));

        // --- Automatic level control for the captions copy ---
        // Sherpa works best when speech arrives around -25 dBFS, whatever the device's mic
        // sensitivity or the user's hearing-aid gain. The envelope follows rises in level
        // quickly (so loud speech is turned down at once) but falls slowly (so the gain
        // stays steady through pauses instead of pumping up the background noise).
        // This copy is independent of mGain: the hearing-aid slider no longer changes captions.
        float blockSeconds = static_cast<float>(framesToProcess) / static_cast<float>(std::max(mSampleRate, 1));
        float envCoeff = rawRms > mAgcEnvelope
                ? 1.0f - std::exp(-blockSeconds / kAgcAttackSeconds)
                : 1.0f - std::exp(-blockSeconds / kAgcReleaseSeconds);
        mAgcEnvelope += envCoeff * (rawRms - mAgcEnvelope);
        float desiredGain = std::clamp(kAgcTargetRms / std::max(mAgcEnvelope, 1e-7f), 1.0f, kAgcMaxGain);
        mAgcGain += (1.0f - std::exp(-blockSeconds / kAgcGainSmoothSeconds)) * (desiredGain - mAgcGain);

        float sumSquares = 0.0f, boostPeak = 0.0f;
        int32_t overFullScale = 0;
        for (int i = 0; i < framesToProcess; ++i) {
            float sample = inputData[i] * mAgcGain;
            float absBoost = std::abs(sample);
            if (absBoost > 1.0f) overFullScale++;
            boostPeak = std::max(boostPeak, absBoost);
            // Hard ceiling so a sudden bang before the level control reacts can't overdrive Sherpa
            sample = std::clamp(sample, -1.0f, 1.0f);
            mGainedBuffer[i] = sample;
            sumSquares += sample * sample;
        }
        // Diagnostics (lock-free; this thread is the only writer, the reader resets)
        mStatRawPeak.store(std::max(mStatRawPeak.load(std::memory_order_relaxed), rawPeak), std::memory_order_relaxed);
        mStatBoostPeak.store(std::max(mStatBoostPeak.load(std::memory_order_relaxed), boostPeak), std::memory_order_relaxed);
        mStatRawSumSq.store(mStatRawSumSq.load(std::memory_order_relaxed) + rawSumSq, std::memory_order_relaxed);
        mStatBoostSumSq.store(mStatBoostSumSq.load(std::memory_order_relaxed) + sumSquares, std::memory_order_relaxed);
        mStatOverFullScale.fetch_add(overFullScale, std::memory_order_relaxed);
        mStatTotal.fetch_add(framesToProcess, std::memory_order_relaxed);

        // Level for the on-screen visualiser. Kept on the old scale (mic x hearing gain x 10)
        // so the visualiser looks the same as before the captions got their own level control.
        float rms = rawRms * currentGain * 10.0f;

        // Exponential moving average for smoothing the level
        float alpha = 0.1f;
        float currentLevel = mTranscriptionLevel.load(std::memory_order_acquire);
        mTranscriptionLevel.store(currentLevel * (1.0f - alpha) + rms * alpha, std::memory_order_release);

        pushToTranscriptionFifo(mGainedBuffer, framesToProcess);
    } else {
        auto *outputData = static_cast<float *>(audioData);

        if (mIsTranscriptModeEnabled.load(std::memory_order_acquire)) {
            std::fill_n(outputData, numFrames, 0.0f);
            return oboe::DataCallbackResult::Continue;
        }

        // Pre-buffering logic to prevent snapping from minor clock drift/jitter
        uint32_t framesAvailable = mFifoBuffer->getFullFramesAvailable();
        if (mIsBuffering) {
            if (framesAvailable >= static_cast<uint32_t>(numFrames * 4)) {
                mIsBuffering = false;
            } else {
                std::fill_n(outputData, numFrames, 0.0f);
                return oboe::DataCallbackResult::Continue;
            }
        }

        int32_t framesRead = mFifoBuffer->read(outputData, numFrames);

        // Cache atomic loads for the duration of this callback
        const float currentGain = mGain.load(std::memory_order_acquire);
        const bool dynamicsEnabled = mIsDynamicsProcessingEnabled.load(std::memory_order_acquire);
        const bool trebleEnabled = mIsTrebleBoostEnabled.load(std::memory_order_acquire);

        if (framesRead > 0) {
            for (int i = 0; i < framesRead; i++) {
                float rawSample = outputData[i];

                // 1. PRIMARY PATH (The "Hearing Aid" stream)
                float processedSample = rawSample;
                if (trebleEnabled) {
                    processedSample = applyTrebleBoost(processedSample);
                }
                float primarySignal = processedSample * currentGain;

                // 2. SAFETY: Dynamics Processing
                if (dynamicsEnabled) {
                    outputData[i] = applySoftKneeLimiter(primarySignal);
                } else {
                    outputData[i] = std::clamp(primarySignal, -1.1f, 1.1f);
                }
            }

            if (framesRead < numFrames) {
                // We ran out of frames! Enter buffering mode to avoid repeated snaps
                std::fill_n(outputData + framesRead, numFrames - framesRead, 0.0f);
                mIsBuffering = true;
            }
        } else {
            std::fill_n(outputData, numFrames, 0.0f);
            mIsBuffering = true;
        }
    }
    return oboe::DataCallbackResult::Continue;
}

void HarkAudioEngine::pushToTranscriptionFifo(const float* data, int32_t numFrames) {
    if (!mTranscriptionFifo || !data || numFrames <= 0) return;

    static int32_t logCounter = 0;
    if (++logCounter % 1000 == 0) {
        __android_log_print(ANDROID_LOG_INFO, TAG, "Pushing to transcription FIFO: %d frames", numFrames);
    }

    int32_t written = mTranscriptionFifo->write(data, numFrames);
    if (written < numFrames) {
        // If the FIFO is full, we simply drop the remaining frames to maintain real-time safety.
    }
}


float HarkAudioEngine::applyTrebleBoost(float input) {
    float output = mB0 * input + mB1 * mX1 + mB2 * mX2 - mA1 * mY1 - mA2 * mY2;
    mX2 = mX1;
    mX1 = input;
    mY2 = mY1;
    mY1 = output;
    return output;
}

void HarkAudioEngine::updateTrebleBoostCoefficients(int32_t sampleRate) {
    const float f0 = 3000.0f;
    const float gainDb = 8.0f; // Slightly more boost for clarity
    const float A = powf(10, gainDb / 40.0f);
    const float w0 = 2.0f * (float)M_PI * f0 / (float)sampleRate;
    const float cosW0 = cosf(w0);
    const float sinW0 = sinf(w0);
    const float alpha = sinW0 / 2.0f; // S=1

    const float a0 = (A + 1.0f) - (A - 1.0f) * cosW0 + 2.0f * sqrtf(A) * alpha;
    mB0 = (A * ((A + 1.0f) + (A - 1.0f) * cosW0 + 2.0f * sqrtf(A) * alpha)) / a0;
    mB1 = (-2.0f * A * ((A - 1.0f) + (A + 1.0f) * cosW0)) / a0;
    mB2 = (A * ((A + 1.0f) + (A - 1.0f) * cosW0 - 2.0f * sqrtf(A) * alpha)) / a0;
    mA1 = (2.0f * ((A - 1.0f) - (A + 1.0f) * cosW0)) / a0;
    mA2 = ((A + 1.0f) - (A - 1.0f) * cosW0 - 2.0f * sqrtf(A) * alpha) / a0;

    // Reset filter state
    mX1 = mX2 = mY1 = mY2 = 0;
}

float HarkAudioEngine::applySoftKneeLimiter(float input) {
    const float threshold = 0.75f; // Slightly lower for safety
    const float kneeWidth = 0.15f;

    // Attack must be fast to catch peaks. Release must be slow to prevent "hissing/pumping" distortion.
    // At 48kHz, 0.05 is ~0.4ms attack. 0.0005 is ~40ms release.
    const float attack = 0.05f;
    const float release = 0.0005f;

    float absInput = std::abs(input);

    // Envelope follower
    if (absInput > mEnvelope) {
        mEnvelope = absInput * attack + mEnvelope * (1.0f - attack);
    } else {
        mEnvelope = absInput * release + mEnvelope * (1.0f - release);
    }

    if (mEnvelope <= threshold - kneeWidth / 2.0f) return input;

    // Proper gain reduction instead of hard-clipping the waveform
    float targetGain = 1.0f;
    if (mEnvelope >= threshold + kneeWidth / 2.0f) {
        targetGain = threshold / mEnvelope;
    } else {
        // Soft knee region
        float diff = mEnvelope - (threshold - kneeWidth / 2.0f);
        float reduction = (diff * diff) / (2.0f * kneeWidth);
        targetGain = (mEnvelope - reduction) / mEnvelope;
    }

    return input * targetGain;
}

void HarkAudioEngine::onErrorAfterClose(oboe::AudioStream *audioStream, oboe::Result error) {
    __android_log_print(ANDROID_LOG_ERROR, TAG, "Stream error: %s", oboe::convertToText(error));

    // Exclusive low-latency streams are torn down by the OS on route changes and
    // screen-off. Oboe requires reopening the stream after ErrorDisconnected.
    if (error != oboe::Result::ErrorDisconnected) return;
    if (!mShouldBeStreaming.load(std::memory_order_acquire)) return;

    bool expected = false;
    if (!mRestartPending.compare_exchange_strong(expected, true)) return;

    std::lock_guard<std::mutex> lock(mRestartThreadLock);
    if (mRestartThread.joinable()) {
        mRestartThread.join();
    }
    mRestartThread = std::thread([this] { restartStreams(); });
}

void HarkAudioEngine::restartStreams() {
    for (int attempt = 0; attempt < 3; ++attempt) {
        // Give the new audio route time to settle before reopening
        std::this_thread::sleep_for(std::chrono::milliseconds(250 << attempt));
        if (!mShouldBeStreaming.load(std::memory_order_acquire)) break;

        std::lock_guard<std::mutex> lock(mStreamLock);
        if (!mShouldBeStreaming.load(std::memory_order_acquire)) break;

        if (openStreamsLocked()) {
            __android_log_print(ANDROID_LOG_INFO, TAG,
                    "Streams restarted after disconnect (attempt %d)", attempt + 1);
            mRestartPending.store(false, std::memory_order_release);
            return;
        }
        __android_log_print(ANDROID_LOG_WARN, TAG,
                "Stream restart attempt %d failed", attempt + 1);
    }
    __android_log_print(ANDROID_LOG_ERROR, TAG, "Giving up on stream restart");
    mRestartPending.store(false, std::memory_order_release);
}
