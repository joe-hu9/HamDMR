package com.hamdmr.app.audio

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.util.Log

/**
 * Streaming 8 kHz mono PCM playback for decoded DMR voice (60 ms per ODTP audio packet).
 */
class VoicePlayer {
    private val lock = Any()
    private var track: AudioTrack? = null
    private var active = false

    fun start() {
        synchronized(lock) {
            if (active) return
            val created = createTrack()
            if (created == null) {
                Log.w(TAG, "Unable to create AudioTrack for voice playback")
                return
            }
            track = created
            active = true
            runCatching { created.play() }.exceptionOrNull()?.let {
                Log.w(TAG, "AudioTrack playback failed to start", it)
                active = false
                runCatching { created.release() }
                track = null
            }
        }
    }

    fun write(samples: ShortArray, offset: Int, count: Int) {
        synchronized(lock) {
            if (!active) return
            val t = track ?: return
            try {
                t.write(samples, offset, count, AudioTrack.WRITE_BLOCKING)
            } catch (t: Throwable) {
                Log.w(TAG, "AudioTrack write failed", t)
            }
        }
    }

    fun end() {
        synchronized(lock) {
            active = false
            val t = track
            track = null
            if (t != null) {
                runCatching { t.pause() }
                runCatching { t.flush() }
                runCatching { t.release() }
            }
        }
    }

    private fun createTrack(): AudioTrack? {
        return try {
            val minBuffer = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuffer <= 0) return null
            val bufferBytes = maxOf(minBuffer, VoiceCapture.BLOCK_SAMPLES * 2 * 2) // 120ms，与 v1.1.84 一致
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val format = AudioFormat.Builder()
                .setSampleRate(SAMPLE_RATE)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
            AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (t: Throwable) {
            Log.w(TAG, "AudioTrack creation failed", t)
            null
        }
    }

    companion object {
        const val SAMPLE_RATE = 8000
        private const val TAG = "HamDMR-Audio"
    }
}

/**
 * Captures 8 kHz mono 16-bit PCM from the microphone and emits 60 ms blocks (480 samples),
 * matching the three-AMBE-frame cadence of ODTP voice packets.
 */
class VoiceCapture(
    private val onBlock: (ShortArray) -> Unit,
    private val onError: (String) -> Unit
) {
    @Volatile
    private var running = false
    private var record: AudioRecord? = null
    private var thread: Thread? = null

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (running) return true
        val recorder = createRecorder() ?: return false
        try {
            recorder.startRecording()
            if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                runCatching { recorder.release() }
                return false
            }
        } catch (t: Throwable) {
            Log.w(TAG, "AudioRecord start failed", t)
            runCatching { recorder.release() }
            return false
        }
        record = recorder
        running = true
        val worker = Thread({ captureLoop(recorder) }, "HamDMR-Capture")
        thread = worker
        worker.start()
        return true
    }

    fun stop() {
        running = false
        val recorder = record
        record = null
        runCatching { recorder?.stop() }
        val worker = thread
        thread = null
        if (worker != null && worker !== Thread.currentThread()) {
            runCatching { worker.join(600) }
        }
        runCatching { recorder?.release() }
    }

    private fun captureLoop(recorder: AudioRecord) {
        val block = ShortArray(BLOCK_SAMPLES)
        var filled = 0
        try {
            while (running) {
                val read = recorder.read(block, filled, BLOCK_SAMPLES - filled, AudioRecord.READ_BLOCKING)
                if (read > 0) {
                    filled += read
                    if (filled == BLOCK_SAMPLES) {
                        onBlock(block.copyOf())
                        filled = 0
                    }
                } else if (read < 0) {
                    if (running) onError("麦克风读取失败")
                    break
                }
            }
        } catch (t: Throwable) {
            if (running) onError("麦克风读取异常")
        }
    }

    @SuppressLint("MissingPermission")
    private fun createRecorder(): AudioRecord? {
        // 原始麦克风优先，避免系统语音通信链路的 AEC/AGC 处理改变音量
        for (source in intArrayOf(MediaRecorder.AudioSource.MIC, MediaRecorder.AudioSource.VOICE_COMMUNICATION)) {
            try {
                val minBuffer = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                if (minBuffer <= 0) continue
                val bufferBytes = maxOf(minBuffer, BLOCK_SAMPLES * 2 * 3)
                val recorder = AudioRecord.Builder()
                    .setAudioSource(source)
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(SAMPLE_RATE)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(bufferBytes)
                    .build()
                if (recorder.state == AudioRecord.STATE_INITIALIZED) {
                    return recorder
                }
                runCatching { recorder.release() }
            } catch (t: Throwable) {
                Log.w(TAG, "AudioRecord creation failed for source $source", t)
            }
        }
        return null
    }

    companion object {
        const val SAMPLE_RATE = 8000
        const val BLOCK_SAMPLES = 480
        private const val TAG = "HamDMR-Audio"
    }
}
