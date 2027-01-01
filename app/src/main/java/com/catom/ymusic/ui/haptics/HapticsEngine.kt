package com.catom.ymusic.ui.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import com.catom.ymusic.data.api.HapticStrength
import com.catom.ymusic.data.prefs.AppSettings
import kotlin.math.roundToInt

/**
 * Adaptive tactile feedback engine:
 * - Linear X-axis motors with HAL primitives (e.g. Galaxy S22): crisp Composition primitives,
 *   with MAX level tuned to match the punchy alarm-wheel click.
 * - Predefined-effect devices (e.g. newer Xiaomi/Redmi/Tecno HALs): verified EFFECT_TICK / EFFECT_CLICK.
 * - Standard LRA / ERM motors (Tecno, Redmi, budget/mid-range): motor-adapted OneShot / Waveform
 *   with adaptive VibrationAttributes (falling back to USAGE_HARDWARE_FEEDBACK when OS TOUCH is OFF).
 */
class HapticsEngine(
    context: Context,
    private val settingsProvider: () -> AppSettings
) {
    private val appContext = context.applicationContext
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Vibrator::class.java)
    }

    private val hasHardwareVibrator: Boolean by lazy {
        vibrator?.hasVibrator() == true
    }

    private val supportsTickPrimitive: Boolean by lazy {
        hasHardwareVibrator &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            runCatching {
                vibrator?.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_TICK) == true
            }.getOrDefault(false)
    }

    private val supportsClickPrimitive: Boolean by lazy {
        hasHardwareVibrator &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            runCatching {
                vibrator?.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK) == true
            }.getOrDefault(false)
    }

    private val hasAmplitudeControl: Boolean by lazy {
        hasHardwareVibrator &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            runCatching { vibrator?.hasAmplitudeControl() == true }.getOrDefault(false)
    }

    private var lastRevolverTickMs = 0L

    fun revolverTick(view: View? = null) {
        val s = settingsProvider()
        if (!s.hapticsRevolver) return
        val now = System.currentTimeMillis()
        if (now - lastRevolverTickMs < 28L) return
        lastRevolverTickMs = now

        val isMax = s.hapticStrength == HapticStrength.MAX
        val scale = s.hapticStrength.scale

        // 1. Rich linear motor primitives (Samsung flagship, Pixel, etc.)
        val playedPrimitive = if (isMax && supportsClickPrimitive) {
            tryCompose {
                addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f)
            }
        } else if (supportsTickPrimitive) {
            val tickScale = (scale * 0.85f).coerceIn(0.3f, 1.0f)
            tryCompose {
                addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, tickScale)
            }
        } else {
            false
        }
        if (playedPrimitive) return

        // 2. Predefined HAL effect (only if explicitly supported on API 30+, or API 29)
        val predefinedId = if (isMax) VibrationEffect.EFFECT_CLICK else VibrationEffect.EFFECT_TICK
        if (tryPredefinedIfSupported(predefinedId)) return

        // 3. Adaptive OneShot for Redmi / Tecno / ERM & basic LRA motors
        val oneShotMs = if (isMax) 20L else (13L + (scale * 5f).roundToInt()).toLong()
        val amp = if (isMax) 255 else (175 + (75 * scale).roundToInt()).coerceIn(1, 255)
        if (tryOneShot(oneShotMs, amp)) return

        view?.performHapticFeedback(
            HapticFeedbackConstants.CLOCK_TICK,
            HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
        )
    }

    fun revolverLock(view: View? = null) {
        val s = settingsProvider()
        if (!s.hapticsRevolver) return
        val isMax = s.hapticStrength == HapticStrength.MAX
        val scale = s.hapticStrength.scale

        if (supportsTickPrimitive && supportsClickPrimitive) {
            val played = tryCompose {
                addPrimitive(
                    VibrationEffect.Composition.PRIMITIVE_TICK,
                    if (isMax) 0.6f else (scale * 0.45f).coerceIn(0.25f, 1f)
                )
                addPrimitive(
                    VibrationEffect.Composition.PRIMITIVE_CLICK,
                    if (isMax) 1.0f else (scale * 0.92f).coerceIn(0.35f, 1f),
                    24
                )
            }
            if (played) return
        }

        val predefinedId = if (isMax) VibrationEffect.EFFECT_HEAVY_CLICK else VibrationEffect.EFFECT_CLICK
        if (tryPredefinedIfSupported(predefinedId)) return

        val oneShotMs = if (isMax) 28L else (18L + (scale * 6f).roundToInt()).toLong()
        val amp = if (isMax) 255 else (195 + (60 * scale).roundToInt()).coerceIn(1, 255)
        if (tryOneShot(oneShotMs, amp)) return

        view?.performHapticFeedback(
            HapticFeedbackConstants.CONTEXT_CLICK,
            HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
        )
    }

    fun dockClick(view: View? = null) {
        val s = settingsProvider()
        if (!s.hapticsDock) return
        val isMax = s.hapticStrength == HapticStrength.MAX
        val scale = s.hapticStrength.scale

        if (supportsClickPrimitive) {
            val clickScale = if (isMax) 1.0f else (scale * 0.9f).coerceIn(0.35f, 1f)
            val played = tryCompose {
                addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, clickScale)
            }
            if (played) return
        }

        if (tryPredefinedIfSupported(VibrationEffect.EFFECT_CLICK)) return

        val oneShotMs = if (isMax) 22L else (15L + (scale * 5f).roundToInt()).toLong()
        val amp = if (isMax) 255 else (185 + (70 * scale).roundToInt()).coerceIn(1, 255)
        if (tryOneShot(oneShotMs, amp)) return

        view?.performHapticFeedback(
            HapticFeedbackConstants.CONTEXT_CLICK,
            HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
        )
    }

    fun softTap(view: View? = null) {
        val s = settingsProvider()
        if (!s.hapticsDock && !s.hapticsRevolver) return
        val isMax = s.hapticStrength == HapticStrength.MAX
        val scale = s.hapticStrength.scale

        if (supportsTickPrimitive) {
            val tapScale = if (isMax) 0.9f else (scale * 0.65f).coerceIn(0.25f, 1f)
            val played = tryCompose {
                addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, tapScale)
            }
            if (played) return
        }

        if (tryPredefinedIfSupported(VibrationEffect.EFFECT_TICK)) return

        val oneShotMs = if (isMax) 16L else (11L + (scale * 4f).roundToInt()).toLong()
        val amp = if (isMax) 230 else (155 + (75 * scale).roundToInt()).coerceIn(1, 255)
        if (tryOneShot(oneShotMs, amp)) return

        view?.performHapticFeedback(
            HapticFeedbackConstants.KEYBOARD_TAP,
            HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
        )
    }

    private inline fun tryCompose(block: VibrationEffect.Composition.() -> Unit): Boolean {
        val v = vibrator ?: return false
        if (!hasHardwareVibrator || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        return runCatching {
            val comp = VibrationEffect.startComposition()
            comp.block()
            vibrateWithTouchAttrs(v, comp.compose())
            true
        }.getOrDefault(false)
    }

    private fun tryPredefinedIfSupported(effectId: Int): Boolean {
        val v = vibrator ?: return false
        if (!hasHardwareVibrator || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val supported = runCatching {
                v.areAllEffectsSupported(effectId) == Vibrator.VIBRATION_EFFECT_SUPPORT_YES
            }.getOrDefault(false)
            if (!supported) return false
        }
        return runCatching {
            vibrateWithTouchAttrs(v, VibrationEffect.createPredefined(effectId))
            true
        }.getOrDefault(false)
    }

    private fun tryOneShot(durationMs: Long, amplitude: Int): Boolean {
        val v = vibrator ?: return false
        if (!hasHardwareVibrator) return false
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amp = if (hasAmplitudeControl) amplitude.coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE
                vibrateWithTouchAttrs(v, VibrationEffect.createOneShot(durationMs, amp))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(durationMs)
            }
            true
        }.getOrDefault(false)
    }

    private fun vibrateWithTouchAttrs(v: Vibrator, effect: VibrationEffect) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val systemTouchOn = runCatching {
                Settings.System.getInt(
                    appContext.contentResolver,
                    Settings.System.HAPTIC_FEEDBACK_ENABLED,
                    1
                ) != 0
            }.getOrDefault(true)
            val usage = if (systemTouchOn) {
                VibrationAttributes.USAGE_TOUCH
            } else {
                VibrationAttributes.USAGE_HARDWARE_FEEDBACK
            }
            val attrs = VibrationAttributes.Builder()
                .setUsage(usage)
                .build()
            v.vibrate(effect, attrs)
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(effect)
        }
    }
}
