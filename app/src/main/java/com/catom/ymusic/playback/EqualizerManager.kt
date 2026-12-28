package com.catom.ymusic.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import com.catom.ymusic.data.prefs.AppSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class EqBandInfo(
    val index: Int,
    val centerFreqLabel: String,
    val minMb: Int,
    val maxMb: Int
)

class EqualizerManager {
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var boundSessionId: Int = 0

    private val _bands = MutableStateFlow(defaultBands())
    val bands: StateFlow<List<EqBandInfo>> = _bands.asStateFlow()

    private val _isAttached = MutableStateFlow(false)
    val isAttached: StateFlow<Boolean> = _isAttached.asStateFlow()

    fun attachToSession(sessionId: Int, settings: AppSettings) {
        if (sessionId <= 0) return
        if (boundSessionId == sessionId && equalizer != null) {
            applySettings(settings)
            return
        }
        release()
        boundSessionId = sessionId
        runCatching {
            val eq = Equalizer(0, sessionId)
            equalizer = eq
            val range = eq.bandLevelRange
            val minMb = range.getOrElse(0) { -1500 }.toInt()
            val maxMb = range.getOrElse(1) { 1500 }.toInt()
            val count = eq.numberOfBands.toInt().coerceAtLeast(1)
            val parsed = (0 until count).map { idx ->
                val hz = eq.getCenterFreq(idx.toShort()) / 1000
                EqBandInfo(
                    index = idx,
                    centerFreqLabel = formatFreq(hz),
                    minMb = minMb,
                    maxMb = maxMb
                )
            }
            _bands.value = parsed
            _isAttached.value = true
        }.onFailure {
            _isAttached.value = false
        }

        runCatching {
            bassBoost = BassBoost(0, sessionId)
        }
        applySettings(settings)
    }

    fun applySettings(settings: AppSettings) {
        val eq = equalizer
        if (eq != null) {
            runCatching {
                eq.enabled = settings.eqEnabled
                val range = eq.bandLevelRange
                val minMb = range[0].toInt()
                val maxMb = range[1].toInt()
                val count = eq.numberOfBands.toInt()
                for (i in 0 until count) {
                    val norm = settings.eqBands.getOrElse(i) { 0f }.coerceIn(-1f, 1f)
                    val targetMb = if (norm >= 0f) {
                        (norm * maxMb).toInt()
                    } else {
                        (-norm * minMb).toInt()
                    }
                    eq.setBandLevel(i.toShort(), targetMb.toShort())
                }
            }
        }
        bassBoost?.let { bb ->
            runCatching {
                bb.enabled = settings.eqEnabled && settings.bassBoost > 0.01f
                if (bb.strengthSupported) {
                    bb.setStrength((settings.bassBoost * 1000f).toInt().coerceIn(0, 1000).toShort())
                }
            }
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
        boundSessionId = 0
        _isAttached.value = false
    }

    private fun formatFreq(hz: Int): String =
        if (hz >= 1000) {
            val khz = hz / 1000.0
            if (khz % 1.0 == 0.0) "${khz.toInt()} кГц" else String.format("%.1f кГц", khz)
        } else {
            "$hz Гц"
        }

    private fun defaultBands(): List<EqBandInfo> = listOf(
        EqBandInfo(0, "60 Гц", -1500, 1500),
        EqBandInfo(1, "230 Гц", -1500, 1500),
        EqBandInfo(2, "910 Гц", -1500, 1500),
        EqBandInfo(3, "3.6 кГц", -1500, 1500),
        EqBandInfo(4, "14 кГц", -1500, 1500)
    )
}
