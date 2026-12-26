@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package cz.mares.lode

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.AVFAudio.*
import platform.Foundation.*
import platform.UIKit.*

@Composable
actual fun rememberFeedbackController(bridge: PlatformBridge): FeedbackController {
    val controller = remember(bridge) {
        IosFeedbackController(bridge)
    }
    DisposableEffect(controller) {
        onDispose {
            controller.release()
        }
    }
    return controller
}

private fun ByteArray.toNSDataSafe(): NSData {
    if (isEmpty()) return NSData()
    return usePinned { pinned ->
        NSData.create(bytes = pinned.addressOf(0), length = size.toULong())
    }
}

private class IosFeedbackController(
    private val bridge: PlatformBridge
) : FeedbackController {

    override var soundEnabled: Boolean by mutableStateOf(
        bridge.loadPref("sound_enabled") != "false"
    )
        private set

    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val playerPools = mutableMapOf<SoundEffectKind, List<AVAudioPlayer>>()
    private val poolCursors = mutableMapOf<SoundEffectKind, Int>()

    private val lightImpact = UIImpactFeedbackGenerator(style = UIImpactFeedbackStyle.UIImpactFeedbackStyleLight)
    private val mediumImpact = UIImpactFeedbackGenerator(style = UIImpactFeedbackStyle.UIImpactFeedbackStyleMedium)
    private val heavyImpact = UIImpactFeedbackGenerator(style = UIImpactFeedbackStyle.UIImpactFeedbackStyleHeavy)
    private val notificationGen = UINotificationFeedbackGenerator()

    init {
        try {
            val session = AVAudioSession.sharedInstance()
            session.setCategory(AVAudioSessionCategoryAmbient, error = null)
            session.setActive(true, error = null)
        } catch (_: Throwable) {
        }

        // Synteza WAV vzorku na pozadi, aby studeny start UI na iOS nebyl blokovan
        bgScope.launch {
            val builtData = SoundEffectKind.entries.mapNotNull { kind ->
                try {
                    kind to NavalAudioSynthesizer.buildWav(kind)
                } catch (_: Throwable) {
                    null
                }
            }
            withContext(Dispatchers.Main) {
                for ((kind, wavBytes) in builtData) {
                    try {
                        val nsData = wavBytes.toNSDataSafe()
                        val instances = mutableListOf<AVAudioPlayer>()
                        repeat(2) {
                            val p = AVAudioPlayer(data = nsData, error = null)
                            p.prepareToPlay()
                            instances.add(p)
                        }
                        playerPools[kind] = instances
                        poolCursors[kind] = 0
                    } catch (_: Throwable) {
                    }
                }
            }
        }
    }

    override fun toggleSound() {
        soundEnabled = !soundEnabled
        bridge.savePref("sound_enabled", if (soundEnabled) "true" else "false")
    }

    private fun play(kind: SoundEffectKind, volume: Float) {
        if (!soundEnabled) return
        val pool = playerPools[kind] ?: return
        if (pool.isEmpty()) return
        val cursor = poolCursors[kind] ?: 0
        val player = pool[cursor % pool.size]
        poolCursors[kind] = (cursor + 1) % pool.size
        try {
            player.stop()
            player.currentTime = 0.0
            player.volume = volume
            player.play()
        } catch (_: Throwable) {
        }
    }

    override fun onWaterSplash() {
        play(SoundEffectKind.SPLASH, volume = 0.85f)
        lightImpact.prepare()
        lightImpact.impactOccurred()
    }

    override fun onExplosionHit() {
        play(SoundEffectKind.EXPLOSION, volume = 0.95f)
        heavyImpact.prepare()
        heavyImpact.impactOccurred()
    }

    override fun onShipSunk() {
        play(SoundEffectKind.SUNK, volume = 1.0f)
        notificationGen.prepare()
        notificationGen.notificationOccurred(UINotificationFeedbackType.UINotificationFeedbackTypeSuccess)
    }

    override fun onDiceRoll() {
        play(SoundEffectKind.DICE, volume = 0.8f)
        mediumImpact.prepare()
        mediumImpact.impactOccurred()
    }

    override fun onTap() {
        play(SoundEffectKind.TAP, volume = 0.55f)
        lightImpact.prepare()
        lightImpact.impactOccurred()
    }

    override fun onInvalid() {
        notificationGen.prepare()
        notificationGen.notificationOccurred(UINotificationFeedbackType.UINotificationFeedbackTypeWarning)
    }

    override fun onVictory() {
        play(SoundEffectKind.VICTORY, volume = 0.9f)
        notificationGen.prepare()
        notificationGen.notificationOccurred(UINotificationFeedbackType.UINotificationFeedbackTypeSuccess)
    }

    override fun onDefeat() {
        play(SoundEffectKind.DEFEAT, volume = 0.85f)
        notificationGen.prepare()
        notificationGen.notificationOccurred(UINotificationFeedbackType.UINotificationFeedbackTypeError)
    }

    fun release() {
        bgScope.cancel()
        for (pool in playerPools.values) {
            for (player in pool) {
                try {
                    player.stop()
                } catch (_: Throwable) {
                }
            }
        }
        playerPools.clear()
    }
}
