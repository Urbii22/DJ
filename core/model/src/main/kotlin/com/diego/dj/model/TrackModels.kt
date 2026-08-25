package com.diego.dj.model

@JvmInline
value class TrackId(val value: Long)

/** Canonical position in the source sample rate, never in output-device frames. */
@JvmInline
value class SourceFrame(val value: Long) {
    init {
        require(value >= 0L) { "SourceFrame must be non-negative" }
    }
}

/**
 * Bounded, UI-ready peak levels. The audio engine owns decoding; this model only carries
 * already-downsampled metadata across the product boundary.
 */
data class WaveformData(
    val sampleRate: Int,
    val frameCount: Long,
    val levels: List<Float>,
) {
    init {
        require(sampleRate > 0) { "Waveform sample rate must be positive" }
        require(frameCount >= 0L) { "Waveform frame count must be non-negative" }
        require(levels.size <= MAX_LEVELS) { "Waveform exceeds the UI level budget" }
        require(levels.all { it in 0f..1f }) { "Waveform levels must be normalized" }
    }

    companion object {
        const val MAX_LEVELS: Int = 2048
    }
}

enum class DeckId {
    A,
    B,
}

enum class TrackSourceType {
    MEDIA_STORE,
    SAF,
}

enum class TrackAvailability {
    AVAILABLE,
    MISSING,
    OUTDATED,
}

/** Persistable library identity. URI is retained as a token, never converted to a file path. */
data class LibraryTrack(
    val id: TrackId,
    val uri: String,
    val sourceType: TrackSourceType,
    val title: String,
    val artist: String?,
    val album: String?,
    val durationMs: Long,
    val sourceHash: String?,
    val quickFingerprint: String?,
    val mimeType: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long?,
    val availability: TrackAvailability,
    val sampleRate: Int?,
    val channels: Int?,
    val frameCount: Long?,
    val importedAtMs: Long,
    val updatedAtMs: Long,
) {
    init {
        require(uri.isNotBlank()) { "Track URI must not be blank" }
        require(title.isNotBlank()) { "Track title must not be blank" }
        require(durationMs >= 0L) { "Track duration must be non-negative" }
        require(sizeBytes >= 0L) { "Track size must be non-negative" }
        require(sampleRate == null || sampleRate > 0) { "Track sample rate must be positive" }
        require(channels == null || channels > 0) { "Track channels must be positive" }
        require(frameCount == null || frameCount >= 0L) { "Track frame count must be non-negative" }
        require(importedAtMs >= 0L) { "Track import time must be non-negative" }
        require(updatedAtMs >= importedAtMs) { "Track update time must not precede import time" }
    }
}

enum class Stem {
    VOCALS,
    DRUMS,
    BASS,
    OTHER,
}

enum class StemPreset(val gains: Map<Stem, Float>) {
    ALL(mapOf(Stem.VOCALS to 1f, Stem.DRUMS to 1f, Stem.BASS to 1f, Stem.OTHER to 1f)),
    INSTRUMENTAL(mapOf(Stem.VOCALS to 0f, Stem.DRUMS to 1f, Stem.BASS to 1f, Stem.OTHER to 1f)),
    ACAPELLA(mapOf(Stem.VOCALS to 1f, Stem.DRUMS to 0f, Stem.BASS to 0f, Stem.OTHER to 0f)),
    RHYTHM(mapOf(Stem.VOCALS to 0f, Stem.DRUMS to 1f, Stem.BASS to 1f, Stem.OTHER to 0f)),
    DRUMS(mapOf(Stem.VOCALS to 0f, Stem.DRUMS to 1f, Stem.BASS to 0f, Stem.OTHER to 0f)),
}

/**
 * Set de stems importado desde fuera del dispositivo y validado en almacenamiento privado.
 * La resolución a ficheros concretos es propiedad de la capa de plataforma; features solo
 * necesitan identidad y nombre.
 */
data class ImportedStemSet(
    val trackId: TrackId,
    val name: String,
) {
    init {
        require(name.isNotBlank()) { "Stem set name must not be blank" }
    }
}

data class TrackSummary(
    val id: TrackId,
    val title: String,
    val artist: String?,
    val bpm: Double?,
    val durationMs: Long,
)
