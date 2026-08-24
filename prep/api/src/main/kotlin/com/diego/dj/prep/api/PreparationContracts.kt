package com.diego.dj.prep.api

import com.diego.dj.model.TrackId

enum class PrepState {
    NOT_ANALYZED,
    QUEUED,
    PROCESSING,
    READY,
    FAILED,
}

data class PreparationJob(
    val id: Long,
    val trackId: TrackId,
    val state: PrepState,
    val progress: Float,
)

interface PreparationRepository {
    fun observeJobs(): kotlinx.coroutines.flow.Flow<List<PreparationJob>>
}
