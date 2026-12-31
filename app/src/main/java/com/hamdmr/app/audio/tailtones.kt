package com.hamdmr.app.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 发射尾音。
 *
 * 优先使用 res/raw 中的真实录音（Wikimedia Commons 自由许可音频），
 * 在首次使用时解码为 8kHz 单声道 PCM 并缓存；解码失败时回退到内置合成音。
 */
object TailTones {
    val options = listOf(
        "ROOSTER" to "公鸡叫声",
        "COW" to "牛叫声",
        "SHEEP" to "羊叫声",
        "MDC1200" to "MDC1200 信令"
    )

    /** 尾音最长 5 秒，实际时长由设置项决定 */
    private const val MAX_SECONDS = 5.0
    private val cache = HashMap<String, ShortArray>()
    private val decodeFailed = HashSet<String>()

    @Synchronized
    fun load(
        context: Context,
        type: String,
        seconds: Int = 3,
        customPath: String = "",
        ident: Int = 0
    ): ShortArray {
        val duration = seconds.coerceIn(1, MAX_SECONDS.toInt())
        val isCustom = type == "CUSTOM" && customPath.isNotBlank()
        // 自定义音频按原始声音播放：不截取能量片段、不做归一化
        val keepOriginal = isCustom
        val source = if (isCustom) "CUSTOM@$customPath" else type
        val key = "$source:$duration"
        cache[key]?.let { return it }
        if (type == "MDC1200") {
            return generateMdc1200(ident).also { cache[key] = it }
        }
        val failedKey = "decode:$source"
        if (!decodeFailed.contains(failedKey)) {
            val decoded = if (isCustom) {
                runCatching { decodeFile(customPath, duration, keepOriginal = true) }.getOrNull()
            } else {
                val id = rawId(context, type)
                if (id != 0) runCatching { decodeRaw(context, id, duration) }.getOrNull() else null
            }
            if (decoded != null && decoded.isNotEmpty()) {
                cache[key] = decoded
                return decoded
            }
            decodeFailed.add(failedKey)
        }
        // 自定义音频解码失败时回退到公鸡叫声
        return generate(if (isCustom) "ROOSTER" else type).also { cache[key] = it }
    }

    /** 用户更换自定义音频后清空解码缓存 */
    @Synchronized
    fun clearCache() {
        cache.clear()
        decodeFailed.clear()
    }

    // ---------------------------------------------------------------------------------------------
    // MDC-1200 信令：1200 baud FSK，mark=1200Hz / space=1800Hz。
    // 帧结构：前导交替位 + 同步字 0x0245 + 48 位数据块（16 位识别码 + 8 位附加 +
    // 8 位操作码 + 4 位参数 + 12 位 BCH 校验，生成多项式 x^12+x^10+x^8+x^5+x^4+x^3+1）。
    // ---------------------------------------------------------------------------------------------

    private fun generateMdc1200(ident: Int): ShortArray {
        val sampleRate = VoiceCapture.SAMPLE_RATE
        val bits = ArrayList<Boolean>(96)
        // 前导：12 位交替（1,0,1,0...）
        repeat(12) { bits.add(it % 2 == 0) }
        // 同步字 0x0245，MSB 先发
        for (i in 15 downTo 0) bits.add((0x0245 ushr i) and 1 == 1)
        // 数据块 36 位：识别码（DMR ID 低 16 位）+ 附加 0x00 + 操作码 0x01（PTT-ID）+ 参数 0x0
        val uid = ident and 0xFFFF
        val dataBits = ArrayList<Boolean>(36)
        for (i in 15 downTo 0) dataBits.add((uid ushr i) and 1 == 1)
        for (i in 7 downTo 0) dataBits.add((0x00 ushr i) and 1 == 1)
        for (i in 7 downTo 0) dataBits.add((0x01 ushr i) and 1 == 1)
        repeat(4) { dataBits.add(false) }
        bits.addAll(dataBits)
        // BCH(48,36) 校验：36 位数据对生成多项式取余
        var remainder = 0
        for (bit in dataBits) {
            remainder = ((remainder shl 1) or if (bit) 1 else 0) and 0xFFF
            if (remainder and 0x1000 != 0) remainder = (remainder xor 0x16F6) and 0xFFF
        }
        for (i in 11 downTo 0) bits.add((remainder ushr i) and 1 == 1)

        val samplesPerBit = sampleRate / 1200.0
        val leadSamples = (sampleRate * 0.02).toInt()
        val toneSamples = (bits.size * samplesPerBit).toInt()
        val tailSamples = (sampleRate * 0.03).toInt()
        val output = ShortArray(leadSamples + toneSamples + tailSamples)
        val random = java.util.Random(1200L)
        for (index in 0 until toneSamples) {
            val bitIndex = (index / samplesPerBit).toInt().coerceIn(0, bits.size - 1)
            val frequency = if (bits[bitIndex]) 1200.0 else 1800.0
            val t = index / sampleRate.toDouble()
            val phase = 2.0 * PI * frequency * t
            var wave = sin(phase) * 0.62 + (random.nextDouble() * 2.0 - 1.0) * 0.06
            val progress = index.toDouble() / toneSamples
            val envelope = when {
                progress < 0.02 -> progress / 0.02
                progress > 0.97 -> (1.0 - progress) / 0.03
                else -> 1.0
            }
            output[leadSamples + index] = (wave * envelope * Short.MAX_VALUE)
                .roundToInt().coerceIn(-32768, 32767).toShort()
        }
        return output
    }

    private fun rawId(context: Context, type: String): Int {
        val name = when (type) {
            "ROOSTER" -> "tail_rooster"
            "COW" -> "tail_cow"
            else -> return 0
        }
        return context.resources.getIdentifier(name, "raw", context.packageName)
    }

    private fun decodeRaw(context: Context, resId: Int, maxSeconds: Int): ShortArray? {
        val extractor = MediaExtractor()
        try {
            context.resources.openRawResourceFd(resId)?.use { afd ->
                extractor.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            } ?: return null
            return decodeExtractor(extractor, maxSeconds, keepOriginal = false)
        } finally {
            runCatching { extractor.release() }
        }
    }

    /** 解码用户上传的音频文件（常见格式由系统解码器支持）；keepOriginal 时按原始声音输出 */
    private fun decodeFile(path: String, maxSeconds: Int, keepOriginal: Boolean): ShortArray? {
        val file = java.io.File(path)
        if (!file.exists() || file.length() == 0L) return null
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(path)
            return decodeExtractor(extractor, maxSeconds, keepOriginal)
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun decodeExtractor(
        extractor: MediaExtractor,
        maxSeconds: Int,
        keepOriginal: Boolean
    ): ShortArray? {
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val candidate = extractor.getTrackFormat(i)
                val mime = candidate.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    format = candidate
                    break
                }
            }
            val mediaFormat = format ?: return null
            if (trackIndex < 0) return null
            val mime = mediaFormat.getString(MediaFormat.KEY_MIME) ?: return null
            val sourceRate = mediaFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
            val channels = mediaFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            extractor.selectTrack(trackIndex)

            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(mediaFormat, null, null, 0)
            codec.start()
            val maxSourceFrames = (sourceRate * (maxSeconds + SECONDS_MARGIN)).toInt()
            val source = ShortArray(maxSourceFrames * channels)
            var sourceFrames = 0
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            val deadline = System.currentTimeMillis() + DECODE_TIMEOUT_MS
            try {
                while (!outputDone && System.currentTimeMillis() < deadline) {
                    if (!inputDone) {
                        val inIndex = codec.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
                        if (inIndex >= 0) {
                            val input = codec.getInputBuffer(inIndex)
                            if (input == null) {
                                inputDone = true
                            } else {
                                input.clear()
                                val size = extractor.readSampleData(input, 0)
                                if (size < 0) {
                                    codec.queueInputBuffer(
                                        inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                    )
                                    inputDone = true
                                } else {
                                    codec.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                                    extractor.advance()
                                }
                            }
                        }
                    }
                    val outIndex = codec.dequeueOutputBuffer(info, DEQUEUE_TIMEOUT_US)
                    if (outIndex >= 0) {
                        if (info.size > 0) {
                            val output = codec.getOutputBuffer(outIndex)
                            if (output != null) {
                                output.position(info.offset)
                                output.limit(info.offset + info.size)
                                val shorts = ShortArray(info.size / 2)
                                output.order(ByteOrder.nativeOrder()).asShortBuffer().get(shorts)
                                val frames = shorts.size / channels
                                val copyFrames = minOf(frames, maxSourceFrames - sourceFrames)
                                if (copyFrames > 0) {
                                    System.arraycopy(
                                        shorts, 0, source, sourceFrames * channels,
                                        copyFrames * channels
                                    )
                                    sourceFrames += copyFrames
                                }
                            }
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                    if (sourceFrames >= maxSourceFrames) outputDone = true
                }
            } finally {
                runCatching { codec.stop() }
                runCatching { codec.release() }
            }
            if (sourceFrames == 0) return null

            val mono = ShortArray(sourceFrames) { frame ->
                if (channels == 1) {
                    source[frame]
                } else {
                    var sum = 0
                    for (channel in 0 until channels) sum += source[frame * channels + channel]
                    (sum / channels).toShort()
                }
            }
            return resampleAndTrim(mono, sourceRate, maxSeconds, keepOriginal)
    }

    /**
     * 降采样到 8kHz；内建录音截取能量最强的指定秒数并归一化，
     * 自定义音频（keepOriginal）从开头按原始音量播放，仅加淡入淡出防爆音。
     */
    private fun resampleAndTrim(
        mono: ShortArray,
        sourceRate: Int,
        maxSeconds: Int,
        keepOriginal: Boolean
    ): ShortArray {
        val targetCount = minOf(
            (mono.size * VoiceCapture.SAMPLE_RATE.toDouble() / sourceRate).toInt(),
            (maxSeconds * VoiceCapture.SAMPLE_RATE)
        )
        if (targetCount <= 0) return ShortArray(0)
        // 降采样前先做抗混叠低通（截止 0.45×目标率），避免高频折叠产生金属杂音
        val filtered = if (sourceRate > VoiceCapture.SAMPLE_RATE) {
            lowpass(mono, sourceRate, VoiceCapture.SAMPLE_RATE)
        } else {
            FloatArray(mono.size) { mono[it].toFloat() }
        }
        val resampled = ShortArray(targetCount) { i ->
            val position = i * sourceRate.toDouble() / VoiceCapture.SAMPLE_RATE
            val index = position.toInt().coerceIn(0, filtered.size - 1)
            val next = (index + 1).coerceAtMost(filtered.size - 1)
            val fraction = position - index
            (filtered[index] * (1 - fraction) + filtered[next] * fraction)
                .roundToInt().toShort()
        }
        val window = resampled.copyOf()
        var bestStart = 0
        if (resampled.size >= targetCount && resampled.size > WINDOW_STEP) {
            var bestEnergy = -1L
            var start = 0
            while (start + targetCount <= resampled.size) {
                var energy = 0L
                for (i in start until start + targetCount) energy += abs(resampled[i].toInt()).toLong()
                if (energy > bestEnergy) {
                    bestEnergy = energy
                    bestStart = start
                }
                start += WINDOW_STEP
            }
        }
        val slice = if (keepOriginal) {
            // 原始声音：从头播放，不搜索能量最强片段
            if (resampled.size <= targetCount) resampled else resampled.copyOfRange(0, targetCount)
        } else if (bestStart == 0 && window.size == targetCount) {
            window
        } else {
            resampled.copyOfRange(bestStart, (bestStart + targetCount).coerceAtMost(resampled.size))
        }
        if (keepOriginal) {
            // 原始音量输出：仅钳位与 5ms 淡入淡出，不做峰值归一化
            val fade = (VoiceCapture.SAMPLE_RATE * 0.005).toInt().coerceAtLeast(1)
            return ShortArray(slice.size) { i ->
                var value: Int = slice[i].toInt()
                if (i < fade) value = (value * i.toFloat() / fade).toInt()
                val tailIndex = slice.size - 1 - i
                if (tailIndex < fade) value = (value * tailIndex.toFloat() / fade).toInt()
                value.coerceIn(-32768, 32767).toShort()
            }
        }
        var peak = 0
        for (sample in slice) peak = maxOf(peak, abs(sample.toInt()))
        if (peak == 0) return slice
        val scale = (TARGET_PEAK / peak.toFloat()).coerceAtMost(12f)
        val fade = (VoiceCapture.SAMPLE_RATE * 0.005).toInt().coerceAtLeast(1)
        return ShortArray(slice.size) { i ->
            var value = slice[i] * scale
            if (i < fade) value *= i.toFloat() / fade
            val tailIndex = slice.size - 1 - i
            if (tailIndex < fade) value *= tailIndex.toFloat() / fade
            value.roundToInt().coerceIn(-32768, 32767).toShort()
        }
    }

    private const val SECONDS_MARGIN = 1.5
    private const val DECODE_TIMEOUT_MS = 8_000L
    private const val DEQUEUE_TIMEOUT_US = 10_000L
    private const val WINDOW_STEP = 400
    private const val TARGET_PEAK = 26_000f

    /** 窗函数法 FIR 低通：截止频率为 0.45×目标采样率，防止降采样混叠 */
    private fun lowpass(input: ShortArray, sourceRate: Int, targetRate: Int): FloatArray {
        val taps = 63
        val cutoff = 0.45 * targetRate / sourceRate
        val kernel = FloatArray(taps)
        var sum = 0f
        val mid = (taps - 1) / 2.0
        for (i in 0 until taps) {
            val x = i - mid
            val sinc = if (abs(x) < 1e-9) {
                2.0 * cutoff
            } else {
                sin(2.0 * PI * cutoff * x) / (PI * x)
            }
            val window = 0.54 - 0.46 * cos(2.0 * PI * i / (taps - 1))
            kernel[i] = (sinc * window).toFloat()
            sum += kernel[i]
        }
        if (sum > 0f) {
            for (i in 0 until taps) kernel[i] /= sum
        }
        val output = FloatArray(input.size)
        for (i in input.indices) {
            var acc = 0f
            val start = (i - taps + 1).coerceAtLeast(0)
            for (j in start..i) {
                acc += input[j].toFloat() * kernel[i - j]
            }
            output[i] = acc
        }
        return output
    }

    // ---------------------------------------------------------------------------------------------
    // 合成音回退
    // ---------------------------------------------------------------------------------------------

    private data class ToneEvent(
        val start: Double,
        val duration: Double,
        val fromHz: Double,
        val toHz: Double,
        val gain: Double = 1.0,
        val noise: Double = 0.0,
        val pulseHz: Double = 0.0,
        val vibratoHz: Double = 0.0,
        val vibratoDepth: Double = 0.0
    )

    private fun generate(type: String): ShortArray = when (type) {
        "ROOSTER" -> render(
            1.02,
            listOf(
                ToneEvent(0.00, 0.18, 520.0, 880.0, noise = 0.08),
                ToneEvent(0.17, 0.18, 850.0, 1180.0, noise = 0.06),
                ToneEvent(0.36, 0.27, 1120.0, 720.0, noise = 0.08),
                ToneEvent(0.68, 0.30, 780.0, 430.0, noise = 0.10, vibratoHz = 8.0, vibratoDepth = 0.05)
            )
        )
        "COW" -> render(
            0.92,
            listOf(
                ToneEvent(0.0, 0.88, 165.0, 108.0, noise = 0.04, vibratoHz = 5.2, vibratoDepth = 0.035)
            )
        )
        "SHEEP" -> render(
            1.15,
            listOf(
                ToneEvent(0.00, 0.38, 720.0, 620.0, noise = 0.12, vibratoHz = 7.5, vibratoDepth = 0.06),
                ToneEvent(0.42, 0.42, 680.0, 580.0, noise = 0.12, vibratoHz = 7.5, vibratoDepth = 0.06)
            )
        )
        else -> render(
            0.43,
            listOf(
                ToneEvent(0.00, 0.12, 1250.0, 1250.0, gain = 0.85),
                ToneEvent(0.15, 0.10, 1650.0, 1650.0, gain = 0.90),
                ToneEvent(0.28, 0.12, 920.0, 920.0, gain = 0.80)
            )
        )
    }

    private fun render(duration: Double, events: List<ToneEvent>): ShortArray {
        val output = FloatArray((duration * VoiceCapture.SAMPLE_RATE).roundToInt())
        val random = java.util.Random(4601L)
        for (event in events) {
            val first = (event.start * VoiceCapture.SAMPLE_RATE).roundToInt().coerceAtLeast(0)
            val count = (event.duration * VoiceCapture.SAMPLE_RATE).roundToInt().coerceAtLeast(1)
            val last = (first + count).coerceAtMost(output.size)
            var phase = 0.0
            for (index in first until last) {
                val t = (index - first).toDouble() / VoiceCapture.SAMPLE_RATE
                val progress = (index - first).toDouble() / count.toDouble()
                var frequency = event.fromHz + (event.toHz - event.fromHz) * progress
                if (event.vibratoHz > 0.0) {
                    frequency *= 1.0 + event.vibratoDepth * sin(2.0 * PI * event.vibratoHz * t)
                }
                phase += 2.0 * PI * frequency / VoiceCapture.SAMPLE_RATE
                var wave = sin(phase) + 0.34 * sin(2.0 * phase) + 0.14 * sin(3.0 * phase)
                if (event.pulseHz > 0.0) {
                    wave *= 0.45 + 0.55 * abs(sin(2.0 * PI * event.pulseHz * t))
                }
                if (event.noise > 0.0) {
                    wave = wave * (1.0 - event.noise) + (random.nextDouble() * 2.0 - 1.0) * event.noise
                }
                val attack = (t / 0.010).coerceIn(0.0, 1.0)
                val release = ((event.duration - t) / 0.025).coerceIn(0.0, 1.0)
                output[index] += (wave * event.gain * attack * release).toFloat()
            }
        }
        var peak = 0f
        for (sample in output) peak = maxOf(peak, abs(sample))
        if (peak == 0f) return ShortArray(output.size)
        val scale = 0.62f * Short.MAX_VALUE / peak
        return ShortArray(output.size) { i ->
            (output[i] * scale).roundToInt().coerceIn(-32768, 32767).toShort()
        }
    }
}
