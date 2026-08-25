package com.diego.dj.prep.analysis

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.diego.dj.common.DjError
import com.diego.dj.common.DjErrorException
import com.diego.dj.prep.api.MonoPcmSource
import java.io.FileDescriptor
import java.nio.ByteOrder

/**
 * Decodifica un audio del dispositivo y entrega mono en float para análisis.
 *
 * Recibe un descriptor ya resuelto por la capa de plataforma: este módulo no toca `content://`
 * ni convierte URIs en rutas. El descriptor sigue siendo propiedad de quien lo abrió.
 */
class MediaCodecMonoPcmSource private constructor(
    private val extractor: MediaExtractor,
    private val codec: MediaCodec,
    override val sampleRate: Int,
    private val channelCount: Int,
    override val estimatedFrameCount: Long,
) : MonoPcmSource {

    private val bufferInfo = MediaCodec.BufferInfo()
    private var pcmEncoding: Int = AudioFormat.ENCODING_PCM_16BIT
    private var pending: FloatArray = FloatArray(0)
    private var pendingOffset = 0
    private var inputDone = false
    private var outputDone = false
    private var idleDrains = 0
    private var closed = false

    override suspend fun read(destination: FloatArray): Int {
        if (closed) return -1
        var written = 0
        while (written < destination.size) {
            if (pendingOffset < pending.size) {
                val take = minOf(destination.size - written, pending.size - pendingOffset)
                pending.copyInto(destination, written, pendingOffset, pendingOffset + take)
                written += take
                pendingOffset += take
                continue
            }
            if (outputDone) break
            if (drainOnce()) {
                idleDrains = 0
            } else if (++idleDrains > MAX_IDLE_DRAINS) {
                // El decoder dejó de producir sin señalar EOS: se corta en vez de girar sin fin.
                outputDone = true
            }
        }
        return if (written == 0 && outputDone) -1 else written
    }

    /** Devuelve true cuando ha producido muestras o ha terminado; false si conviene reintentar. */
    private fun drainOnce(): Boolean {
        feedInput()
        return when (val outputIndex = codec.dequeueOutputBuffer(bufferInfo, DEQUEUE_TIMEOUT_US)) {
            MediaCodec.INFO_TRY_AGAIN_LATER -> false
            MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                pcmEncoding = runCatching { codec.outputFormat.getInteger(MediaFormat.KEY_PCM_ENCODING) }
                    .getOrDefault(AudioFormat.ENCODING_PCM_16BIT)
                false
            }
            else -> {
                if (outputIndex < 0) return false
                val buffer = codec.getOutputBuffer(outputIndex)
                if (buffer != null && bufferInfo.size > 0) {
                    buffer.position(bufferInfo.offset)
                    buffer.limit(bufferInfo.offset + bufferInfo.size)
                    pending = downmix(buffer.order(ByteOrder.nativeOrder()))
                    pendingOffset = 0
                }
                codec.releaseOutputBuffer(outputIndex, false)
                if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                true
            }
        }
    }

    private fun feedInput() {
        if (inputDone) return
        val inputIndex = codec.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
        if (inputIndex < 0) return
        val buffer = codec.getInputBuffer(inputIndex) ?: return
        val size = extractor.readSampleData(buffer, 0)
        if (size < 0) {
            codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            inputDone = true
            return
        }
        codec.queueInputBuffer(inputIndex, 0, size, extractor.sampleTime, 0)
        extractor.advance()
    }

    /** Media de canales: el análisis de tempo no gana nada con estéreo y sí cuesta el doble. */
    private fun downmix(buffer: java.nio.ByteBuffer): FloatArray {
        val isFloat = pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT
        val samples = if (isFloat) {
            val floats = buffer.asFloatBuffer()
            FloatArray(floats.remaining()).also(floats::get)
        } else {
            val shorts = buffer.asShortBuffer()
            FloatArray(shorts.remaining()) { shorts.get(it) / SHORT_SCALE }
        }
        if (channelCount <= 1) return samples
        val frames = samples.size / channelCount
        return FloatArray(frames) { frame ->
            var sum = 0f
            for (channel in 0 until channelCount) sum += samples[frame * channelCount + channel]
            sum / channelCount
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        runCatching { codec.stop() }
        runCatching { codec.release() }
        runCatching { extractor.release() }
    }

    companion object {
        private const val DEQUEUE_TIMEOUT_US = 10_000L
        private const val SHORT_SCALE = 32768f
        private const val MAX_IDLE_DRAINS = 512

        /**
         * Abre el primer track de audio del descriptor. El FD debe seguir vivo durante todo el
         * análisis; quien lo abrió lo cierra.
         */
        fun open(
            fileDescriptor: FileDescriptor,
            offset: Long,
            length: Long,
        ): Result<MediaCodecMonoPcmSource> = runCatching {
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(fileDescriptor, offset, length)
                val trackIndex = (0 until extractor.trackCount).firstOrNull { index ->
                    extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)
                        ?.startsWith("audio/") == true
                } ?: throw DjErrorException(DjError.UnsupportedFormat)
                val format = extractor.getTrackFormat(trackIndex)
                extractor.selectTrack(trackIndex)
                val mime = format.getString(MediaFormat.KEY_MIME)
                    ?: throw DjErrorException(DjError.UnsupportedFormat)
                val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                val durationUs = runCatching { format.getLong(MediaFormat.KEY_DURATION) }.getOrDefault(0L)
                val codec = MediaCodec.createDecoderByType(mime)
                codec.configure(format, null, null, 0)
                codec.start()
                MediaCodecMonoPcmSource(
                    extractor = extractor,
                    codec = codec,
                    sampleRate = sampleRate,
                    channelCount = channels.coerceAtLeast(1),
                    estimatedFrameCount = durationUs * sampleRate / 1_000_000L,
                )
            } catch (cause: Throwable) {
                runCatching { extractor.release() }
                throw cause
            }
        }
    }
}
