package com.thivyanstudios.hark.data

import com.thivyanstudios.hark.data.local.TranscriptionDao
import com.thivyanstudios.hark.data.local.TranscriptionEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TranscriptionRepository @Inject constructor(
    private val transcriptionDao: TranscriptionDao
) {
    val allTranscriptions: Flow<List<TranscriptionEntity>> = transcriptionDao.getAllTranscriptions()

    suspend fun insert(text: String) {
        if (text.isBlank()) return
        transcriptionDao.insertTranscription(TranscriptionEntity(text = text))
    }

    /** Debug builds only: fills History with [SampleTranscripts] for testing. Returns how many. */
    suspend fun addSamples(): Int {
        val samples = SampleTranscripts.create()
        transcriptionDao.insertAll(samples)
        return samples.size
    }

    suspend fun deleteAll() {
        transcriptionDao.deleteAll()
    }
    
    suspend fun delete(id: Long) {
        transcriptionDao.deleteById(id)
    }

    /** Saves an edited transcript. Blank edits are ignored rather than wiping the entry. */
    suspend fun update(id: Long, text: String) {
        if (text.isBlank()) return
        transcriptionDao.updateText(id, text.trim())
    }
}
