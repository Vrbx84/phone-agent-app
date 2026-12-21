package com.alam.phoneagent.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

/**
 * Zero-beep, zero-blink continuous AudioRecord Voice Activity Detector (VAD).
 *
 * Unlike Android's one-shot SpeechRecognizer (which times out every few seconds,
 * plays "tun-tun" chimes, and blinks the mic indicator on/off endlessly), this
 * keeps a single quiet AudioRecord stream open in Standby:
 * - Zero system chimes or start/stop beeps
 * - Zero mic on/off blinking
 * - 500ms circular pre-roll buffer so first syllables ("Scroll", "Back") are NEVER clipped
 * - Adaptive ambient noise floor so room fans/silence never trigger false requests
 * - Emits complete utterances as in-memory 16kHz mono PCM WAV bytes (zero disk writes)
 */
class ContinuousVadRecorder(
    private val onAudioLevel: (Float) -> Unit,
    private val onSpeechStateChanged: (Boolean) -> Unit,
    private val onUtteranceReady: (ByteArray) -> Unit,
    private val onInitFailed: (String) -> Unit
) {
    private val running = AtomicBoolean(false)
    private val paused = AtomicBoolean(false)
    private var workerThread: Thread? = null

    val isRunning: Boolean get() = running.get()

    fun start(): Boolean {
        if (running.getAndSet(true)) {
            paused.set(false)
            return true
        }
        paused.set(false)
        workerThread = Thread(::recordLoop, "PhoneAgent-VAD").apply {
            isDaemon = true
            priority = Thread.MAX_PRIORITY - 1
            start()
        }
        return true
    }

    fun setPaused(pause: Boolean) {
        paused.set(pause)
        if (pause) {
            onSpeechStateChanged(false)
            onAudioLevel(0f)
        }
    }

    fun stop() {
        running.set(false)
        paused.set(false)
        val t = workerThread
        workerThread = null
        if (t != null && t !== Thread.currentThread()) {
            runCatching { t.join(350L) }
        }
        onSpeechStateChanged(false)
        onAudioLevel(0f)
    }

    @SuppressLint("MissingPermission")
    private fun createAudioRecord(): AudioRecord? {
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) return null
        val bufferBytes = maxOf(minBuf * 2, FRAME_SAMPLES * 2 * 8)

        val sources = intArrayOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC
        )
        for (src in sources) {
            val rec = runCatching {
                AudioRecord(
                    src,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferBytes
                )
            }.getOrNull()
            if (rec != null && rec.state == AudioRecord.STATE_INITIALIZED) {
                return rec
            }
            runCatching { rec?.release() }
        }
        return null
    }

    private fun recordLoop() {
        val recorder = createAudioRecord()
        if (recorder == null) {
            running.set(false)
            onInitFailed("AudioRecord unavailable")
            return
        }

        val frame = ShortArray(FRAME_SAMPLES)
        val preRoll = ArrayDeque<ShortArray>(PRE_ROLL_FRAMES)
        val utterance = ArrayList<ShortArray>(128)

        var noiseFloor = 180.0
        var inSpeech = false
        var triggerStreak = 0
        var silenceFrames = 0
        var realVoicedFrames = 0
        var uiTick = 0
        var levelSmooth = 0f

        try {
            runCatching { recorder.startRecording() }.onFailure {
                running.set(false)
                onInitFailed(it.message ?: "Mic start failed")
                return
            }

            while (running.get()) {
                val read = recorder.read(frame, 0, FRAME_SAMPLES)
                if (read <= 0) {
                    Thread.sleep(15L)
                    continue
                }

                if (paused.get()) {
                    if (inSpeech) {
                        inSpeech = false
                        utterance.clear()
                        onSpeechStateChanged(false)
                    }
                    preRoll.clear()
                    triggerStreak = 0
                    silenceFrames = 0
                    realVoicedFrames = 0
                    continue
                }

                var sumSq = 0.0
                for (i in 0 until read) {
                    val v = frame[i].toDouble()
                    sumSq += v * v
                }
                val rms = sqrt(sumSq / read)

                // Smooth RMS for Skydive orb equalizer bars (~16 Hz updates)
                val targetNorm = ((rms - 120.0) / 2200.0).toFloat().coerceIn(0f, 1f)
                levelSmooth = levelSmooth * 0.65f + targetNorm * 0.35f
                uiTick++
                if (uiTick >= 3) {
                    uiTick = 0
                    onAudioLevel(levelSmooth)
                }

                val startThresh = maxOf(noiseFloor * 2.9, MIN_START_RMS)
                val keepThresh = maxOf(noiseFloor * 2.0, MIN_KEEP_RMS)
                val copy = frame.copyOf(read)

                if (!inSpeech) {
                    // Maintain circular 500ms pre-roll buffer
                    if (preRoll.size >= PRE_ROLL_FRAMES) preRoll.removeFirst()
                    preRoll.addLast(copy)

                    if (rms >= startThresh) {
                        triggerStreak++
                        if (triggerStreak >= TRIGGER_FRAMES) {
                            inSpeech = true
                            triggerStreak = 0
                            silenceFrames = 0
                            // Count only actual voiced trigger frames — never pre-roll silence!
                            realVoicedFrames = TRIGGER_FRAMES
                            utterance.clear()
                            utterance.addAll(preRoll)
                            preRoll.clear()
                            onSpeechStateChanged(true)
                        }
                    } else {
                        triggerStreak = 0
                        // Adaptive noise floor (faster downward, gentle upward when quiet)
                        val alpha = if (rms < noiseFloor) 0.12 else 0.015
                        noiseFloor = (noiseFloor * (1.0 - alpha) + rms * alpha)
                            .coerceIn(MIN_NOISE_FLOOR, MAX_NOISE_FLOOR)
                    }
                } else {
                    utterance.add(copy)

                    if (rms >= keepThresh) {
                        silenceFrames = 0
                        realVoicedFrames++
                    } else {
                        silenceFrames++
                    }

                    val endedBySilence = silenceFrames >= END_SILENCE_FRAMES
                    val endedByMaxLen = utterance.size >= MAX_UTTERANCE_FRAMES

                    if (endedBySilence || endedByMaxLen) {
                        val framesCopy = utterance.toList()
                        utterance.clear()
                        inSpeech = false
                        silenceFrames = 0
                        triggerStreak = 0
                        onSpeechStateChanged(false)

                        val voicedFrames = realVoicedFrames
                        realVoicedFrames = 0
                        if (voicedFrames >= MIN_VOICED_FRAMES || endedByMaxLen) {
                            val wav = encodeWavPcm16(framesCopy)
                            onUtteranceReady(wav)
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            // Safe exit on service teardown or audio focus revocation
        } finally {
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
            running.set(false)
            onSpeechStateChanged(false)
            onAudioLevel(0f)
        }
    }

    private fun encodeWavPcm16(chunks: List<ShortArray>): ByteArray {
        val totalSamples = chunks.sumOf { it.size }
        val dataSize = totalSamples * 2
        val byteRate = SAMPLE_RATE * 2
        val out = ByteArrayOutputStream(44 + dataSize)

        fun writeAscii(s: String) {
            for (ch in s) out.write(ch.code)
        }
        fun writeIntLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
            out.write((v shr 16) and 0xFF)
            out.write((v shr 24) and 0xFF)
        }
        fun writeShortLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
        }

        writeAscii("RIFF")
        writeIntLE(36 + dataSize)
        writeAscii("WAVE")
        writeAscii("fmt ")
        writeIntLE(16) // PCM chunk size
        writeShortLE(1) // PCM format
        writeShortLE(1) // Mono
        writeIntLE(SAMPLE_RATE)
        writeIntLE(byteRate)
        writeShortLE(2) // Block align
        writeShortLE(16) // Bits per sample
        writeAscii("data")
        writeIntLE(dataSize)

        val buf = ByteArray(totalSamples * 2)
        var pos = 0
        for (chunk in chunks) {
            for (s in chunk) {
                val v = s.toInt()
                buf[pos++] = (v and 0xFF).toByte()
                buf[pos++] = ((v shr 8) and 0xFF).toByte()
            }
        }
        out.write(buf)
        return out.toByteArray()
    }

    companion object {
        private const val SAMPLE_RATE = 16_000
        private const val FRAME_SAMPLES = 320 // 20ms per frame
        private const val PRE_ROLL_FRAMES = 25 // 500ms pre-roll (never clips first word!)
        private const val TRIGGER_FRAMES = 4 // 80ms sustained speech to trigger (cuts bumps/clicks)
        private const val END_SILENCE_FRAMES = 32 // 640ms pause ends command crisply
        private const val MIN_VOICED_FRAMES = 12 // ~240ms minimum real speech
        private const val MAX_UTTERANCE_FRAMES = 400 // 8s max command length
        private const val MIN_NOISE_FLOOR = 110.0
        private const val MAX_NOISE_FLOOR = 950.0
        private const val MIN_START_RMS = 540.0
        private const val MIN_KEEP_RMS = 350.0
    }
}
