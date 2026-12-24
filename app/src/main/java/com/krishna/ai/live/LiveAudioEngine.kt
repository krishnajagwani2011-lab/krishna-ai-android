package com.krishna.ai.live

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

/**
 * Low-latency streaming PCM audio engine for Gemini Live API:
 * - Input:  16 kHz, 16-bit signed LE mono PCM via AudioRecord (VOICE_COMMUNICATION + hardware AEC/NS when supported)
 * - Output: 24 kHz, 16-bit signed LE mono PCM via AudioTrack (MODE_STREAM)
 * - Instant barge-in flush when interrupted by server or user tap/voice.
 */
class LiveAudioEngine(
    private val onMicChunk: (ByteArray) -> Unit,
    private val onMicLevel: (Float) -> Unit,
    private val onLocalBargeIn: () -> Unit
) {
    private var recorder: AudioRecord? = null
    private var track: AudioTrack? = null
    private var aec: AcousticEchoCanceler? = null
    private var ns: NoiseSuppressor? = null
    private var captureThread: Thread? = null
    private val running = AtomicBoolean(false)
    private val micMuted = AtomicBoolean(false)
    private val aiSpeaking = AtomicBoolean(false)
    private val trackLock = Any()

    fun setMuted(muted: Boolean) {
        micMuted.set(muted)
        if (muted) onMicLevel(0f)
    }

    fun setAiSpeaking(speaking: Boolean) {
        aiSpeaking.set(speaking)
    }

    @SuppressLint("MissingPermission")
    fun start(): Result<Unit> = runCatching {
        if (running.get()) return@runCatching
        val minRecBuf = AudioRecord.getMinBufferSize(
            INPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(INPUT_CHUNK_BYTES * 2)

        val ar = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            INPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minRecBuf
        )
        check(ar.state == AudioRecord.STATE_INITIALIZED) { "AudioRecord failed to initialize." }

        if (AcousticEchoCanceler.isAvailable()) {
            runCatching { aec = AcousticEchoCanceler.create(ar.audioSessionId)?.apply { enabled = true } }
        }
        if (NoiseSuppressor.isAvailable()) {
            runCatching { ns = NoiseSuppressor.create(ar.audioSessionId)?.apply { enabled = true } }
        }

        val minPlayBuf = AudioTrack.getMinBufferSize(
            OUTPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4800)

        val at = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(OUTPUT_SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(minPlayBuf * 2)
            .build()

        recorder = ar
        track = at
        running.set(true)
        ar.startRecording()
        at.play()

        captureThread = Thread({
            val buf = ByteArray(INPUT_CHUNK_BYTES)
            var highEnergyFrames = 0
            while (running.get()) {
                val read = ar.read(buf, 0, buf.size)
                if (read > 0 && !micMuted.get()) {
                    val rms = computeRmsNormalized(buf, read)
                    onMicLevel(rms)
                    // Local barge-in heuristic when user speaks loudly over playback
                    if (aiSpeaking.get() && rms > BARGE_IN_RMS_THRESHOLD) {
                        highEnergyFrames++
                        if (highEnergyFrames >= 3) {
                            highEnergyFrames = 0
                            onLocalBargeIn()
                        }
                    } else {
                        highEnergyFrames = 0
                    }
                    onMicChunk(if (read == buf.size) buf.copyOf() else buf.copyOf(read))
                } else if (micMuted.get()) {
                    onMicLevel(0f)
                    Thread.sleep(40)
                }
            }
        }, "KrishnaLiveMic").apply {
            isDaemon = true
            start()
        }
    }

    fun playPcm24k(pcmBytes: ByteArray) {
        if (!running.get() || pcmBytes.isEmpty()) return
        synchronized(trackLock) {
            val at = track ?: return
            if (at.playState != AudioTrack.PLAYSTATE_PLAYING) runCatching { at.play() }
            runCatching { at.write(pcmBytes, 0, pcmBytes.size, AudioTrack.WRITE_BLOCKING) }
        }
    }

    fun flushPlayback() {
        aiSpeaking.set(false)
        synchronized(trackLock) {
            val at = track ?: return
            runCatching {
                at.pause()
                at.flush()
                at.play()
            }
        }
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        aiSpeaking.set(false)
        onMicLevel(0f)
        runCatching { recorder?.stop() }
        runCatching { aec?.release() }
        runCatching { ns?.release() }
        runCatching { recorder?.release() }
        synchronized(trackLock) {
            runCatching {
                track?.pause()
                track?.flush()
                track?.stop()
                track?.release()
            }
            track = null
        }
        aec = null
        ns = null
        recorder = null
        captureThread = null
    }

    companion object {
        const val INPUT_SAMPLE_RATE = 16_000
        const val OUTPUT_SAMPLE_RATE = 24_000
        private const val INPUT_CHUNK_BYTES = 3_200 // 100ms @ 16kHz 16-bit mono
        private const val BARGE_IN_RMS_THRESHOLD = 0.24f

        fun computeRmsNormalized(pcmLe16: ByteArray, length: Int): Float {
            val samples = length / 2
            if (samples <= 0) return 0f
            var sumSq = 0.0
            var i = 0
            while (i + 1 < length) {
                val lo = pcmLe16[i].toInt() and 0xFF
                val hi = pcmLe16[i + 1].toInt()
                val sample = (hi shl 8) or lo
                val norm = sample / 32768.0
                sumSq += norm * norm
                i += 2
            }
            return (sqrt(sumSq / samples) * 3.0).toFloat().coerceIn(0f, 1f)
        }
    }
}
