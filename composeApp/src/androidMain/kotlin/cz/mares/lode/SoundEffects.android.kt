package cz.mares.lode

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.io.File
import java.io.FileOutputStream

@Composable
actual fun rememberFeedbackController(bridge: PlatformBridge): FeedbackController {
    val appContext = LocalContext.current.applicationContext
    val controller = remember(appContext, bridge) {
        AndroidFeedbackController(appContext, bridge)
    }
    DisposableEffect(controller) {
        onDispose {
            controller.release()
        }
    }
    return controller
}

private class AndroidFeedbackController(
    private val context: Context,
    private val bridge: PlatformBridge
) : FeedbackController {

    override var soundEnabled: Boolean by mutableStateOf(
        bridge.loadPref("sound_enabled") != "false"
    )
        private set

    private val soundPool: SoundPool
    private val soundIds = mutableMapOf<SoundEffectKind, Int>()
    private val loadedSampleIds = mutableSetOf<Int>()

    private val vibrator: Vibrator? by lazy {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (_: Throwable) {
            null
        }
    }

    init {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        soundPool = SoundPool.Builder()
            .setMaxStreams(6)
            .setAudioAttributes(attrs)
            .build()

        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                synchronized(loadedSampleIds) {
                    loadedSampleIds.add(sampleId)
                }
            }
        }

        try {
            for (kind in SoundEffectKind.entries) {
                val wavBytes = NavalAudioSynthesizer.buildWav(kind)
                val cacheFile = File(context.cacheDir, "lode_sfx_${kind.name.lowercase()}_v1.wav")
                if (!cacheFile.exists() || cacheFile.length() != wavBytes.size.toLong()) {
                    FileOutputStream(cacheFile).use { it.write(wavBytes) }
                }
                val id = soundPool.load(cacheFile.absolutePath, 1)
                soundIds[kind] = id
            }
        } catch (_: Throwable) {
        }
    }

    override fun toggleSound() {
        soundEnabled = !soundEnabled
        bridge.savePref("sound_enabled", if (soundEnabled) "true" else "false")
    }

    private fun play(kind: SoundEffectKind, volume: Float = 0.9f, rate: Float = 1.0f) {
        if (!soundEnabled) return
        val id = soundIds[kind] ?: return
        val ready = synchronized(loadedSampleIds) { id in loadedSampleIds }
        if (!ready) return
        try {
            soundPool.play(id, volume, volume, 1, 0, rate)
        } catch (_: Throwable) {
        }
    }

    private fun vibrateWaveform(timings: LongArray, amplitudes: IntArray, fallbackMs: Long) {
        val vib = vibrator ?: return
        try {
            if (!vib.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (vib.hasAmplitudeControl()) {
                    vib.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
                } else {
                    vib.vibrate(VibrationEffect.createOneShot(fallbackMs, VibrationEffect.DEFAULT_AMPLITUDE))
                }
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(fallbackMs)
            }
        } catch (_: Throwable) {
        }
    }

    override fun onWaterSplash() {
        play(SoundEffectKind.SPLASH, volume = 0.85f)
        vibrateWaveform(
            timings = longArrayOf(0L, 18L),
            amplitudes = intArrayOf(0, 75),
            fallbackMs = 18L
        )
    }

    override fun onExplosionHit() {
        play(SoundEffectKind.EXPLOSION, volume = 0.95f)
        vibrateWaveform(
            timings = longArrayOf(0L, 38L, 28L, 52L),
            amplitudes = intArrayOf(0, 230, 0, 175),
            fallbackMs = 65L
        )
    }

    override fun onShipSunk() {
        play(SoundEffectKind.SUNK, volume = 1.0f)
        vibrateWaveform(
            timings = longArrayOf(0L, 48L, 35L, 75L, 40L, 55L),
            amplitudes = intArrayOf(0, 255, 0, 240, 0, 140),
            fallbackMs = 130L
        )
    }

    override fun onDiceRoll() {
        play(SoundEffectKind.DICE, volume = 0.8f)
        vibrateWaveform(
            timings = longArrayOf(0L, 14L, 45L, 14L),
            amplitudes = intArrayOf(0, 95, 0, 110),
            fallbackMs = 20L
        )
    }

    override fun onTap() {
        play(SoundEffectKind.TAP, volume = 0.55f)
        vibrateWaveform(
            timings = longArrayOf(0L, 12L),
            amplitudes = intArrayOf(0, 60),
            fallbackMs = 12L
        )
    }

    override fun onInvalid() {
        vibrateWaveform(
            timings = longArrayOf(0L, 24L, 36L, 24L),
            amplitudes = intArrayOf(0, 150, 0, 150),
            fallbackMs = 40L
        )
    }

    override fun onVictory() {
        play(SoundEffectKind.VICTORY, volume = 0.9f)
        vibrateWaveform(
            timings = longArrayOf(0L, 30L, 45L, 35L, 45L, 70L),
            amplitudes = intArrayOf(0, 150, 0, 190, 0, 245),
            fallbackMs = 90L
        )
    }

    override fun onDefeat() {
        play(SoundEffectKind.DEFEAT, volume = 0.85f)
        vibrateWaveform(
            timings = longArrayOf(0L, 65L, 55L, 85L),
            amplitudes = intArrayOf(0, 170, 0, 130),
            fallbackMs = 95L
        )
    }

    fun release() {
        try {
            soundPool.release()
        } catch (_: Throwable) {
        }
    }
}
