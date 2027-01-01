package com.catom.ymusic.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessorChain
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import kotlinx.serialization.Serializable
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh

@Serializable
data class SoundLabConfig(
    val speed: Float = 1.0f,
    val linkPitch: Boolean = true,
    val pitchSemitones: Float = 0f,
    val reverbSize: Float = 0f,
    val reverbMix: Float = 0f,
    val toneCutoff: Float = 1.0f,
    val orbit8dSpeed: Float = 0f,
    val vinylWarmth: Float = 0f,
    val stereoWidth: Float = 0.5f,
    val activePresetId: String = "clean"
) {
    val effectivePitch: Float
        get() = if (linkPitch) {
            speed.coerceIn(0.55f, 1.55f)
        } else {
            2.0.pow((pitchSemitones.coerceIn(-7f, 7f) / 12f).toDouble()).toFloat().coerceIn(0.55f, 1.65f)
        }

    val hasAudioDspEffects: Boolean
        get() = reverbMix > 0.01f ||
            toneCutoff < 0.99f ||
            orbit8dSpeed > 0.01f ||
            vinylWarmth > 0.01f ||
            abs(stereoWidth - 0.5f) > 0.02f

    val isModified: Boolean
        get() = abs(speed - 1.0f) > 0.015f ||
            abs(effectivePitch - 1.0f) > 0.015f ||
            hasAudioDspEffects

    fun matchesPreset(preset: SoundLabPreset): Boolean {
        val o = preset.config
        return abs(speed - o.speed) < 0.02f &&
            linkPitch == o.linkPitch &&
            abs(pitchSemitones - o.pitchSemitones) < 0.1f &&
            abs(reverbSize - o.reverbSize) < 0.03f &&
            abs(reverbMix - o.reverbMix) < 0.03f &&
            abs(toneCutoff - o.toneCutoff) < 0.03f &&
            abs(orbit8dSpeed - o.orbit8dSpeed) < 0.03f &&
            abs(vinylWarmth - o.vinylWarmth) < 0.03f &&
            abs(stereoWidth - o.stereoWidth) < 0.03f
    }
}

data class SoundLabPreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val config: SoundLabConfig
) {
    companion object {
        val BUILT_IN = listOf(
            SoundLabPreset(
                id = "clean",
                title = "Чистый звук",
                subtitle = "1.0× · без эффектов",
                badge = "Bypass",
                config = SoundLabConfig(activePresetId = "clean")
            ),
            SoundLabPreset(
                id = "slowed_reverb",
                title = "Slowed + Reverb",
                subtitle = "0.82× · пластинка · зал",
                badge = "0.82×",
                config = SoundLabConfig(
                    speed = 0.82f,
                    linkPitch = true,
                    reverbSize = 0.72f,
                    reverbMix = 0.36f,
                    toneCutoff = 0.74f,
                    stereoWidth = 0.56f,
                    activePresetId = "slowed_reverb"
                )
            ),
            SoundLabPreset(
                id = "nightcore",
                title = "Nightcore",
                subtitle = "1.22× · ускорение + питч",
                badge = "1.22×",
                config = SoundLabConfig(
                    speed = 1.22f,
                    linkPitch = true,
                    reverbSize = 0.25f,
                    reverbMix = 0.10f,
                    toneCutoff = 1.0f,
                    stereoWidth = 0.55f,
                    activePresetId = "nightcore"
                )
            ),
            SoundLabPreset(
                id = "warm_vinyl",
                title = "Тёплый винил",
                subtitle = "0.97× · лампа и пластинка",
                badge = "Винил",
                config = SoundLabConfig(
                    speed = 0.97f,
                    linkPitch = true,
                    reverbSize = 0.28f,
                    reverbMix = 0.12f,
                    toneCutoff = 0.66f,
                    vinylWarmth = 0.55f,
                    stereoWidth = 0.46f,
                    activePresetId = "warm_vinyl"
                )
            ),
            SoundLabPreset(
                id = "orbit_8d",
                title = "8D Наушники",
                subtitle = "панорама 360° · объём",
                badge = "8D",
                config = SoundLabConfig(
                    speed = 1.0f,
                    linkPitch = true,
                    reverbSize = 0.58f,
                    reverbMix = 0.26f,
                    toneCutoff = 0.92f,
                    orbit8dSpeed = 0.46f,
                    stereoWidth = 0.74f,
                    activePresetId = "orbit_8d"
                )
            ),
            SoundLabPreset(
                id = "behind_wall",
                title = "За стеной",
                subtitle = "приглушённый клуб · эхо",
                badge = "Клуб",
                config = SoundLabConfig(
                    speed = 0.96f,
                    linkPitch = true,
                    reverbSize = 0.80f,
                    reverbMix = 0.46f,
                    toneCutoff = 0.22f,
                    stereoWidth = 0.42f,
                    activePresetId = "behind_wall"
                )
            )
        )
    }
}

/**
 * Pure Kotlin real-time stereo PCM DSP processor running inside ExoPlayer's AudioSink:
 *  - Mid/Side Stereo Width
 *  - Analog Vinyl warmth (soft saturation + micro dust crackle)
 *  - 2-pole musical Low-Pass tone filter (550 Hz .. 20 kHz)
 *  - Stereo Freeverb (8 parallel damped combs + 4 series allpass diffusers per channel)
 *  - Smooth 8D constant-power orbital panner
 *
 * Always stays active once configured so moving sliders takes effect instantaneously with zero hiccups.
 */
@OptIn(UnstableApi::class)
class SoundLabAudioProcessor : BaseAudioProcessor() {

    @Volatile
    private var config = SoundLabConfig()

    private var sampleRate = 44100
    private var channels = 2
    private var isFloatEncoding = false

    // Smoothed parameters for click-free live slider drags
    private var smoothMix = 0f
    private var smoothWidth = 0.5f
    private var smoothLpCoeff = 1f
    private var smoothVinyl = 0f
    private var smooth8d = 0f
    private var orbitPhase = 0.0

    // Cascaded 1-pole low-pass filter states (12 dB/oct)
    private var lp1L = 0f
    private var lp2L = 0f
    private var lp1R = 0f
    private var lp2R = 0f

    // Vinyl dust PRNG & tick envelope
    private var rngState = 0x12345678
    private var dustEnv = 0f
    private var dustSign = 1f
    private var dustHpPrev = 0f

    // Stereo Freeverb buffers (8 combs + 4 allpasses per channel)
    private var combBufL: Array<FloatArray> = emptyArray()
    private var combBufR: Array<FloatArray> = emptyArray()
    private var combIdxL = IntArray(8)
    private var combIdxR = IntArray(8)
    private var combStoreL = FloatArray(8)
    private var combStoreR = FloatArray(8)

    private var apBufL: Array<FloatArray> = emptyArray()
    private var apBufR: Array<FloatArray> = emptyArray()
    private var apIdxL = IntArray(4)
    private var apIdxR = IntArray(4)

    fun updateConfig(next: SoundLabConfig) {
        config = next
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val enc = inputAudioFormat.encoding
        if (enc != C.ENCODING_PCM_16BIT && enc != C.ENCODING_PCM_FLOAT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        if (inputAudioFormat.channelCount !in 1..2 || inputAudioFormat.sampleRate <= 0) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        isFloatEncoding = enc == C.ENCODING_PCM_FLOAT
        channels = inputAudioFormat.channelCount
        if (sampleRate != inputAudioFormat.sampleRate || combBufL.isEmpty()) {
            sampleRate = inputAudioFormat.sampleRate
            allocateReverbBuffers(sampleRate)
        }
        return inputAudioFormat
    }

    override fun isActive(): Boolean = inputAudioFormat != AudioProcessor.AudioFormat.NOT_SET

    override fun onFlush() {
        clearDspState()
    }

    override fun onReset() {
        clearDspState()
        combBufL = emptyArray()
        combBufR = emptyArray()
        apBufL = emptyArray()
        apBufR = emptyArray()
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val cfg = config
        val bytesPerSample = if (isFloatEncoding) 4 else 2
        val frameBytes = bytesPerSample * channels
        val frameCount = remaining / frameBytes
        if (frameCount <= 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }
        val out = replaceOutputBuffer(frameCount * frameBytes)

        // Fast pass-through when all SoundLab PCM effects are neutral and smoothed tails faded out
        if (!cfg.hasAudioDspEffects &&
            smoothMix < 0.0005f &&
            smoothVinyl < 0.0005f &&
            smooth8d < 0.0005f &&
            smoothLpCoeff > 0.995f &&
            abs(smoothWidth - 0.5f) < 0.005f
        ) {
            val prevLimit = inputBuffer.limit()
            inputBuffer.limit(inputBuffer.position() + frameCount * frameBytes)
            out.put(inputBuffer)
            inputBuffer.limit(prevLimit)
            inputBuffer.position(prevLimit)
            out.flip()
            return
        }

        val targetMix = cfg.reverbMix.coerceIn(0f, 1f)
        val targetFeedback = 0.70f + cfg.reverbSize.coerceIn(0f, 1f) * 0.255f
        val damp = 0.28f + (1f - cfg.toneCutoff.coerceIn(0f, 1f)) * 0.42f
        val dampInv = 1f - damp
        val targetWidth = cfg.stereoWidth.coerceIn(0f, 1f)
        val targetVinyl = cfg.vinylWarmth.coerceIn(0f, 1f)
        val target8d = cfg.orbit8dSpeed.coerceIn(0f, 1f)

        // Exponential cutoff mapping 550 Hz .. 20 kHz
        val cutoffNorm = cfg.toneCutoff.coerceIn(0f, 1f)
        val cutoffHz = if (cutoffNorm >= 0.99f) {
            sampleRate * 0.48f
        } else {
            (550.0 * (20_000.0 / 550.0).pow(cutoffNorm.toDouble())).toFloat()
                .coerceAtMost(sampleRate * 0.46f)
        }
        val targetLpCoeff = if (cutoffNorm >= 0.99f) {
            1f
        } else {
            (1.0 - exp(-2.0 * PI * cutoffHz / sampleRate)).toFloat().coerceIn(0.02f, 1f)
        }

        val slew = 0.0025f
        val srF = sampleRate.toFloat()

        for (f in 0 until frameCount) {
            smoothMix += (targetMix - smoothMix) * slew
            smoothWidth += (targetWidth - smoothWidth) * slew
            smoothLpCoeff += (targetLpCoeff - smoothLpCoeff) * slew
            smoothVinyl += (targetVinyl - smoothVinyl) * slew
            smooth8d += (target8d - smooth8d) * slew

            var dryL: Float
            var dryR: Float
            if (isFloatEncoding) {
                dryL = inputBuffer.getFloat()
                dryR = if (channels == 2) inputBuffer.getFloat() else dryL
            } else {
                dryL = inputBuffer.getShort() / 32768f
                dryR = if (channels == 2) inputBuffer.getShort() / 32768f else dryL
            }

            var procL = dryL
            var procR = dryR

            // 1. Mid/Side stereo width
            if (channels == 2 && abs(smoothWidth - 0.5f) > 0.005f) {
                val widthGain = smoothWidth * 2f
                val mid = (procL + procR) * 0.5f
                val side = (procL - procR) * 0.5f * widthGain
                procL = mid + side
                procR = mid - side
            }

            // 2. Analog vinyl warmth + soft dust crackle
            if (smoothVinyl > 0.002f) {
                val drive = 1f + smoothVinyl * 0.65f
                procL = (procL * (1f - smoothVinyl * 0.15f)) + (tanh((procL * drive).toDouble()).toFloat() * smoothVinyl * 0.15f)
                procR = (procR * (1f - smoothVinyl * 0.15f)) + (tanh((procR * drive).toDouble()).toFloat() * smoothVinyl * 0.15f)

                // Sparse subtle dust ticks (~12 per second max at 100% warmth)
                val r = nextRand01()
                if (r < (0.00028f * smoothVinyl)) {
                    dustEnv = (0.010f + nextRand01() * 0.016f) * smoothVinyl
                    dustSign = if (nextRand01() > 0.5f) 1f else -1f
                }
                val noiseHiss = (nextRand01() - 0.5f) * 0.0022f * smoothVinyl
                val rawTick = dustSign * dustEnv + noiseHiss
                dustEnv *= 0.86f
                // High-pass tick so it sounds delicate and airy
                val crackle = rawTick - dustHpPrev
                dustHpPrev = rawTick * 0.82f
                procL += crackle
                procR += crackle * 0.85f
            }

            // 3. Musical 2-pole Low-Pass tone filter
            if (smoothLpCoeff < 0.995f) {
                lp1L += smoothLpCoeff * (procL - lp1L)
                lp2L += smoothLpCoeff * (lp1L - lp2L)
                lp1R += smoothLpCoeff * (procR - lp1R)
                lp2R += smoothLpCoeff * (lp1R - lp2R)
                procL = lp2L
                procR = lp2R
            } else {
                lp1L = procL
                lp2L = procL
                lp1R = procR
                lp2R = procR
            }

            // 4. Stereo Freeverb
            if (smoothMix > 0.001f && combBufL.size == 8) {
                val inputMono = (procL + procR) * 0.016f
                var outL = 0f
                var outR = 0f

                for (i in 0 until 8) {
                    val bL = combBufL[i]
                    val idxL = combIdxL[i]
                    val delayedL = bL[idxL]
                    combStoreL[i] = delayedL * dampInv + combStoreL[i] * damp
                    bL[idxL] = inputMono + combStoreL[i] * targetFeedback
                    combIdxL[i] = if (idxL + 1 >= bL.size) 0 else idxL + 1
                    outL += delayedL

                    val bR = combBufR[i]
                    val idxR = combIdxR[i]
                    val delayedR = bR[idxR]
                    combStoreR[i] = delayedR * dampInv + combStoreR[i] * damp
                    bR[idxR] = inputMono + combStoreR[i] * targetFeedback
                    combIdxR[i] = if (idxR + 1 >= bR.size) 0 else idxR + 1
                    outR += delayedR
                }

                for (i in 0 until 4) {
                    val bL = apBufL[i]
                    val idxL = apIdxL[i]
                    val bufValL = bL[idxL]
                    val newOutL = -outL + bufValL
                    bL[idxL] = outL + bufValL * 0.5f
                    apIdxL[i] = if (idxL + 1 >= bL.size) 0 else idxL + 1
                    outL = newOutL

                    val bR = apBufR[i]
                    val idxR = apIdxR[i]
                    val bufValR = bR[idxR]
                    val newOutR = -outR + bufValR
                    bR[idxR] = outR + bufValR * 0.5f
                    apIdxR[i] = if (idxR + 1 >= bR.size) 0 else idxR + 1
                    outR = newOutR
                }

                val dryGain = 1f - smoothMix * 0.34f
                val wetGain = smoothMix * 1.15f
                procL = procL * dryGain + outL * wetGain
                procR = procR * dryGain + outR * wetGain
            }

            // 5. 8D Orbital panner
            if (channels == 2 && smooth8d > 0.002f) {
                val hz = 0.09 + smooth8d * 0.45
                orbitPhase = (orbitPhase + (2.0 * PI * hz / srF)) % (2.0 * PI)
                val pan = (sin(orbitPhase) * 0.72).toFloat() // -0.72 .. +0.72 keeps ear balance comfortable
                val angle = (pan + 1f) * (PI.toFloat() * 0.25f)
                val gL = cos(angle) * 1.18f
                val gR = sin(angle) * 1.18f
                procL *= gL
                procR *= gR
            }

            // 6. Soft limiter to avoid harsh digital clipping
            procL = softLimit(procL)
            procR = softLimit(procR)

            if (isFloatEncoding) {
                out.putFloat(procL)
                if (channels == 2) out.putFloat(procR)
            } else {
                out.putShort((procL * 32767f).roundToInt().coerceIn(-32768, 32767).toShort())
                if (channels == 2) {
                    out.putShort((procR * 32767f).roundToInt().coerceIn(-32768, 32767).toShort())
                }
            }
        }
        if (inputBuffer.hasRemaining()) {
            inputBuffer.position(inputBuffer.limit())
        }
        out.flip()
    }

    private fun softLimit(x: Float): Float {
        val threshold = 0.82f
        val ax = abs(x)
        if (ax <= threshold) return x
        val headroom = 0.16f // asymptotically approaches 0.98f to avoid 16-bit/DAC clipping
        val limited = threshold + headroom * tanh(((ax - threshold) / headroom).toDouble()).toFloat()
        return if (x >= 0f) limited else -limited
    }

    private fun nextRand01(): Float {
        var x = rngState
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        rngState = x
        return ((x ushr 1) and 0x00FFFFFF) / 16777216f
    }

    private fun allocateReverbBuffers(sr: Int) {
        val scale = sr / 44100.0
        val combLengths = intArrayOf(1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617)
        val apLengths = intArrayOf(556, 441, 341, 225)
        val stereoSpread = (23 * scale).roundToInt().coerceAtLeast(1)

        combBufL = Array(8) { i -> FloatArray((combLengths[i] * scale).roundToInt().coerceAtLeast(32)) }
        combBufR = Array(8) { i -> FloatArray((combLengths[i] * scale).roundToInt().coerceAtLeast(32) + stereoSpread) }
        apBufL = Array(4) { i -> FloatArray((apLengths[i] * scale).roundToInt().coerceAtLeast(16)) }
        apBufR = Array(4) { i -> FloatArray((apLengths[i] * scale).roundToInt().coerceAtLeast(16) + stereoSpread) }
        clearDspState()
    }

    private fun clearDspState() {
        lp1L = 0f; lp2L = 0f; lp1R = 0f; lp2R = 0f
        dustEnv = 0f; dustHpPrev = 0f
        combIdxL.fill(0); combIdxR.fill(0)
        combStoreL.fill(0f); combStoreR.fill(0f)
        apIdxL.fill(0); apIdxR.fill(0)
        combBufL.forEach { it.fill(0f) }
        combBufR.forEach { it.fill(0f) }
        apBufL.forEach { it.fill(0f) }
        apBufR.forEach { it.fill(0f) }
    }
}

/**
 * Custom ExoPlayer AudioProcessorChain running Sonic (speed/pitch) BEFORE SoundLab DSP
 * so reverb tails, 8D rotation, and tone filters remain studio-clean at any playback speed.
 */
@OptIn(UnstableApi::class)
class SoundLabAudioProcessorChain(
    private val soundLabProcessor: SoundLabAudioProcessor
) : AudioProcessorChain {
    private val silenceSkipping = SilenceSkippingAudioProcessor()
    private val sonic = SonicAudioProcessor()
    private val processors: Array<AudioProcessor> = arrayOf(
        silenceSkipping,
        sonic,
        soundLabProcessor
    )

    override fun getAudioProcessors(): Array<AudioProcessor> = processors

    override fun applyPlaybackParameters(playbackParameters: PlaybackParameters): PlaybackParameters {
        sonic.setSpeed(playbackParameters.speed)
        sonic.setPitch(playbackParameters.pitch)
        return playbackParameters
    }

    override fun applySkipSilenceEnabled(skipSilenceEnabled: Boolean): Boolean {
        silenceSkipping.setEnabled(skipSilenceEnabled)
        return skipSilenceEnabled
    }

    override fun getMediaDuration(playoutDuration: Long): Long =
        if (sonic.isActive) sonic.getMediaDuration(playoutDuration) else playoutDuration

    override fun getSkippedOutputFrameCount(): Long = silenceSkipping.skippedFrames
}
