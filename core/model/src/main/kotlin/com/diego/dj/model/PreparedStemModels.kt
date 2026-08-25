package com.diego.dj.model

@JvmInline
value class PreparedSetId(val value: Long)

/**
 * Persistence state of a prepared stem set. READY is only reached after every asset has been
 * validated (frame count, alignment, checksums); a partial set must never persist as READY.
 */
enum class PreparedSetState {
    PENDING,
    READY,
    INVALID,
}

/** One stem file inside a prepared set. Paths are relative to the set directory token. */
data class PreparedStemAsset(
    val relativePath: String,
    val sizeBytes: Long,
    val checksum: String,
) {
    init {
        require(relativePath.isNotBlank()) { "Asset path must not be blank" }
        require(sizeBytes >= 0L) { "Asset size must be non-negative" }
        require(checksum.isNotBlank()) { "Asset checksum must not be blank" }
    }
}

/**
 * Persistable identity of an imported/generated stem set. `sourceHash + pipelineId` identifies the
 * set; the directory is a storage token, never a physical path handed to features. Room only
 * references the assets — real availability is re-verified against the filesystem before use.
 */
data class PreparedStemSet(
    val id: PreparedSetId,
    val trackId: TrackId,
    val sourceHash: String,
    val pipelineId: String,
    val state: PreparedSetState,
    val sampleRate: Int,
    val channels: Int,
    val frameCount: Long,
    val directory: String,
    val assets: Map<Stem, PreparedStemAsset>,
    val createdAtMs: Long,
    val updatedAtMs: Long,
) {
    init {
        require(sourceHash.isNotBlank()) { "Prepared set source hash must not be blank" }
        require(pipelineId.isNotBlank()) { "Prepared set pipeline id must not be blank" }
        require(directory.isNotBlank()) { "Prepared set directory must not be blank" }
        require(sampleRate > 0) { "Prepared set sample rate must be positive" }
        require(channels > 0) { "Prepared set channels must be positive" }
        require(frameCount >= 0L) { "Prepared set frame count must be non-negative" }
        require(createdAtMs >= 0L) { "Prepared set creation time must be non-negative" }
        require(updatedAtMs >= createdAtMs) { "Prepared set update time must not precede creation" }
        if (state == PreparedSetState.READY) {
            require(assets.keys == Stem.entries.toSet()) {
                "A READY prepared set must contain exactly one asset per stem"
            }
        }
    }
}
