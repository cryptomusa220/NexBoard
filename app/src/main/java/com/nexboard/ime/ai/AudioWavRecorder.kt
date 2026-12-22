package com.nexboard.ime.ai

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/**
 * Records 16kHz 16-bit mono PCM audio and wraps it into a standard WAV byte array
 * for direct multimodal submission to Gemini Flash-Lite.
 */
class AudioWavRecorder(
    private val onAmplitude: (Float) -> Unit
) {
    private val sampleRate = 16000
    private val channelConfig = AudioFormat.CHANNEL_IN_MONO
    private val audioFormat = AudioFormat.ENCODING_PCM_16BIT

    @Volatile
    private var isRecording = false
    private var audioRecord: AudioRecord? = null
    private var recordThread: Thread? = null
    private val pcmBuffer = ByteArrayOutputStream()

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        stopAndDiscard()
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
        if (minBuf <= 0) return false

        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            sampleRate,
            channelConfig,
            audioFormat,
            minBuf * 2
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return false
        }

        pcmBuffer.reset()
        audioRecord = recorder
        isRecording = true
        recorder.startRecording()

        recordThread = Thread {
            val readBuf = ByteArray(minBuf)
            while (isRecording) {
                val read = recorder.read(readBuf, 0, readBuf.size)
                if (read > 0) {
                    synchronized(pcmBuffer) {
                        pcmBuffer.write(readBuf, 0, read)
                    }
                    onAmplitude(computeRms(readBuf, read))
                }
            }
        }.apply { start() }

        return true
    }

    fun stopAndGetWav(): ByteArray {
        isRecording = false
        try {
            recordThread?.join(500)
        } catch (_: InterruptedException) {
        }
        recordThread = null

        try {
            audioRecord?.stop()
        } catch (_: Exception) {
        }
        try {
            audioRecord?.release()
        } catch (_: Exception) {
        }
        audioRecord = null

        val pcmData = synchronized(pcmBuffer) { pcmBuffer.toByteArray() }
        pcmBuffer.reset()
        return wrapPcmAsWav(pcmData)
    }

    fun stopAndDiscard() {
        isRecording = false
        try {
            recordThread?.join(300)
        } catch (_: InterruptedException) {
        }
        recordThread = null
        try {
            audioRecord?.stop()
        } catch (_: Exception) {
        }
        try {
            audioRecord?.release()
        } catch (_: Exception) {
        }
        audioRecord = null
        synchronized(pcmBuffer) { pcmBuffer.reset() }
    }

    private fun computeRms(data: ByteArray, length: Int): Float {
        var sum = 0.0
        var count = 0
        var i = 0
        while (i + 1 < length) {
            val sample = (data[i].toInt() and 0xFF) or (data[i + 1].toInt() shl 8)
            val signed = sample.toShort().toDouble() / 32768.0
            sum += signed * signed
            count++
            i += 2
        }
        if (count == 0) return 0f
        return (sqrt(sum / count).toFloat() * 4.5f).coerceIn(0.05f, 1.0f)
    }

    private fun wrapPcmAsWav(pcm: ByteArray): ByteArray {
        val totalDataLen = pcm.size + 36
        val byteRate = sampleRate * 2 // 16-bit mono
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(totalDataLen)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16) // PCM chunk size
        header.putShort(1) // AudioFormat = PCM
        header.putShort(1) // Channels = 1
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort(2) // BlockAlign
        header.putShort(16) // BitsPerSample
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(pcm.size)

        val out = ByteArrayOutputStream(44 + pcm.size)
        out.write(header.array())
        out.write(pcm)
        return out.toByteArray()
    }
}
