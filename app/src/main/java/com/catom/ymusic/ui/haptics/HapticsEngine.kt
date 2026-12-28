package com.catom.ymusic.ui.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import com.catom.ymusic.data.prefs.AppSettings

/**
 * Tactile feedback profiles tuned for linear X-axis motors (e.g., Galaxy S22):
 * - revolverTick: sharp metallic ratchet tick on each detent while spinning the wave drum
 * - revolverLock: firmer chamber-lock click when the selected wave snaps in
 * - dockClick: classic mechanical click on the bottom navigation bar
 * - softTap: crisp minimal feedback for player transport and like toggles
 */
class HapticsEngine(
    context: Context,
    private val settingsProvider: () -> AppSettings
) {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Vibrator::class.java)
    }

    private var lastRevolverTickMs = 0L

    fun revolverTick(view: View? = null) {
        val s = settingsProvider()
        if (!s.hapticsRevolver) return
        val now = System.currentTimeMillis()
        if (now - lastRevolverTickMs < 28L) return
        lastRevolverTickMs = now

        val scale = (s.hapticStrength.scale * 0.72f).coerceIn(0.25f, 1f)
        val played = tryCompose {
            addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, scale)
        }
        if (!played) {
            if (!tryPredefined(VibrationEffect.EFFECT_TICK, 9L, (140 * scale).toInt())) {
                view?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }
    }

    fun revolverLock(view: View? = null) {
        val s = settingsProvider()
        if (!s.hapticsRevolver) return
        val scale = s.hapticStrength.scale
        val played = tryCompose {
            addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, (scale * 0.42f).coerceIn(0.2f, 1f))
            addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, (scale * 0.92f).coerceIn(0.35f, 1f), 26)
        }
        if (!played) {
            if (!tryPredefined(VibrationEffect.EFFECT_CLICK, 14L, (185 * scale).toInt())) {
                view?.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            }
        }
    }

    fun dockClick(view: View? = null) {
        val s = settingsProvider()
        if (!s.hapticsDock) return
        val scale = (s.hapticStrength.scale * 0.9f).coerceIn(0.3f, 1f)
        val played = tryCompose {
            addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, scale)
        }
        if (!played) {
            if (!tryPredefined(VibrationEffect.EFFECT_CLICK, 12L, (175 * scale).toInt())) {
                view?.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            }
        }
    }

    fun softTap(view: View? = null) {
        val s = settingsProvider()
        if (!s.hapticsDock && !s.hapticsRevolver) return
        val scale = (s.hapticStrength.scale * 0.6f).coerceIn(0.22f, 1f)
        val played = tryCompose {
            addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, scale)
        }
        if (!played) {
            if (!tryPredefined(VibrationEffect.EFFECT_TICK, 8L, (130 * scale).toInt())) {
                view?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            }
        }
    }

    private inline fun tryCompose(block: VibrationEffect.Composition.() -> Unit): Boolean {
        val v = vibrator ?: return false
        if (!v.hasVibrator()) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        return runCatching {
            val comp = VibrationEffect.startComposition()
            comp.block()
            v.vibrate(comp.compose())
            true
        }.getOrDefault(false)
    }

    private fun tryPredefined(effectId: Int, fallbackMs: Long, fallbackAmp: Int): Boolean {
        val v = vibrator ?: return false
        if (!v.hasVibrator()) return false
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                v.vibrate(VibrationEffect.createPredefined(effectId))
            } else {
                v.vibrate(
                    VibrationEffect.createOneShot(
                        fallbackMs,
                        fallbackAmp.coerceIn(1, 255)
                    )
                )
            }
            true
        }.getOrDefault(false)
    }
}
