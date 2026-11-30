package cz.mares.lode

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

enum class SoundEffectKind {
    SPLASH,
    EXPLOSION,
    SUNK,
    DICE,
    TAP,
    VICTORY,
    DEFEAT
}

interface FeedbackController {
    val soundEnabled: Boolean
    fun toggleSound()
    fun onWaterSplash()
    fun onExplosionHit()
    fun onShipSunk()
    fun onDiceRoll()
    fun onTap()
    fun onInvalid()
    fun onVictory()
    fun onDefeat()
}

@Composable
expect fun rememberFeedbackController(bridge: PlatformBridge): FeedbackController

@Composable
fun SoundToggleButton(
    feedback: FeedbackController,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = {
            val wasMuted = !feedback.soundEnabled
            feedback.toggleSound()
            if (wasMuted) {
                feedback.onTap()
            }
        },
        modifier = modifier.heightIn(min = 40.dp),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = if (feedback.soundEnabled) "🔊" else "🔇",
            fontSize = 14.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

object NavalAudioSynthesizer {
    private const val SAMPLE_RATE = 32000

    fun buildWav(kind: SoundEffectKind): ByteArray {
        val pcm = when (kind) {
            SoundEffectKind.SPLASH -> synthSplash()
            SoundEffectKind.EXPLOSION -> synthExplosion()
            SoundEffectKind.SUNK -> synthSunk()
            SoundEffectKind.DICE -> synthDice()
            SoundEffectKind.TAP -> synthTap()
            SoundEffectKind.VICTORY -> synthVictory()
            SoundEffectKind.DEFEAT -> synthDefeat()
        }
        return encodeMono16BitWav(pcm, SAMPLE_RATE)
    }

    // Vrstvene splouchnuti vody: dopad na hladinu + rozstrik + bublinky kapek
    private fun synthSplash(): ShortArray {
        val duration = 0.48
        val total = (SAMPLE_RATE * duration).toInt()
        val buf = DoubleArray(total)
        val rng = Random(101)

        var lp = 0.0
        var bp = 0.0
        var plopPhase = 0.0

        for (i in 0 until total) {
            val t = i.toDouble() / SAMPLE_RATE

            // 1. Vstupni vodni dutina (Minnaertova rezonance kapky / strely)
            val plopPart = if (t < 0.095) {
                val freq = if (t < 0.028) {
                    340.0 - (t / 0.028) * 185.0
                } else {
                    155.0 + ((t - 0.028) / 0.067) * 290.0
                }
                plopPhase += 2.0 * PI * freq / SAMPLE_RATE
                sin(plopPhase) * exp(-t * 34.0) * 0.62
            } else {
                0.0
            }

            // 2. Pasmovy rozstrik hladiny
            val noise = rng.nextDouble(-1.0, 1.0)
            val cutoffHz = (1950.0 * exp(-t * 4.2) + 420.0).coerceIn(300.0, 4000.0)
            val f = (2.0 * sin(PI * cutoffHz / SAMPLE_RATE)).coerceIn(0.02, 0.75)
            val q = 0.42
            val hp = noise - lp - q * bp
            bp += f * hp
            lp += f * bp

            val sprayEnv = if (t < 0.014) {
                t / 0.014
            } else {
                exp(-(t - 0.014) * 8.5)
            }
            val sprayPart = bp * sprayEnv * 0.58

            buf[i] = plopPart + sprayPart
        }

        // 3. Drobne probublani kapek dopadajicich zpet na hladinu
        val droplets = arrayOf(
            doubleArrayOf(0.085, 520.0, 890.0, 0.045, 0.24),
            doubleArrayOf(0.145, 670.0, 1140.0, 0.040, 0.20),
            doubleArrayOf(0.215, 460.0, 780.0, 0.050, 0.18),
            doubleArrayOf(0.290, 740.0, 1220.0, 0.038, 0.14),
            doubleArrayOf(0.355, 590.0, 960.0, 0.042, 0.11)
        )
        for (drop in droplets) {
            addBubbleChirp(
                buf = buf,
                startSec = drop[0],
                fStart = drop[1],
                fEnd = drop[2],
                durSec = drop[3],
                amp = drop[4]
            )
        }

        return finalizeSamples(buf, masterGain = 0.92)
    }

    // Hutny vybuch zasahu lodi: razova vlna + sub-basove delo + kovovy dozvuk
    private fun synthExplosion(): ShortArray {
        val duration = 0.56
        val total = (SAMPLE_RATE * duration).toInt()
        val buf = DoubleArray(total)
        val rng = Random(202)

        var boomPhase = 0.0
        var metalPhase1 = 0.0
        var metalPhase2 = 0.0
        var lowNoise = 0.0

        for (i in 0 until total) {
            val t = i.toDouble() / SAMPLE_RATE

            // 1. Sub-basovy raz (125 Hz -> 34 Hz)
            val boomFreq = 34.0 + 92.0 * exp(-t * 15.0)
            boomPhase += 2.0 * PI * boomFreq / SAMPLE_RATE
            val boom = (sin(boomPhase) * 0.82 + sin(boomPhase * 2.0) * 0.28) * exp(-t * 6.8)

            // 2. Explozivni sum s klesajici dolni propusti
            val rawNoise = rng.nextDouble(-1.0, 1.0)
            val alpha = (0.58 * exp(-t * 7.5) + 0.045).coerceIn(0.03, 0.75)
            lowNoise += alpha * (rawNoise - lowNoise)
            val blastEnv = if (t < 0.006) t / 0.006 else exp(-(t - 0.006) * 6.2)
            val blast = lowNoise * blastEnv * 0.95

            // 3. Kratky kovovy naraz do panceře trupu
            metalPhase1 += 2.0 * PI * 312.0 / SAMPLE_RATE
            metalPhase2 += 2.0 * PI * 487.0 / SAMPLE_RATE
            val hull = (sin(metalPhase1) + 0.6 * sin(metalPhase2)) * exp(-t * 28.0) * 0.22

            buf[i] = boom + blast + hull
        }

        return finalizeSamples(buf, masterGain = 0.98)
    }

    // Potopeni lodi: dvojita exploze munice prechazejici do hlubokeho bublani pod hladinou
    private fun synthSunk(): ShortArray {
        val duration = 0.88
        val total = (SAMPLE_RATE * duration).toInt()
        val buf = DoubleArray(total)
        val rng = Random(303)

        var phase1 = 0.0
        var phase2 = 0.0
        var lpNoise = 0.0

        for (i in 0 until total) {
            val t = i.toDouble() / SAMPLE_RATE

            // Prvni zasah
            val f1 = 36.0 + 88.0 * exp(-t * 14.0)
            phase1 += 2.0 * PI * f1 / SAMPLE_RATE
            val hit1 = sin(phase1) * exp(-t * 7.5) * 0.72

            // Druha hlubsi exploze kotelny v t = 0.16s
            val hit2 = if (t >= 0.16) {
                val dt = t - 0.16
                val f2 = 30.0 + 82.0 * exp(-dt * 12.0)
                phase2 += 2.0 * PI * f2 / SAMPLE_RATE
                sin(phase2) * exp(-dt * 5.2) * 0.85
            } else {
                0.0
            }

            val noise = rng.nextDouble(-1.0, 1.0)
            val cutoffAlpha = if (t < 0.16) 0.35 else (0.42 * exp(-(t - 0.16) * 5.0) + 0.04)
            lpNoise += cutoffAlpha.coerceIn(0.03, 0.65) * (noise - lpNoise)
            val rumbleEnv = exp(-t * 3.6)
            buf[i] = hit1 + hit2 + lpNoise * rumbleEnv * 0.75
        }

        // Bublani klesajiciho vraku
        val sinkBubbles = arrayOf(
            doubleArrayOf(0.34, 240.0, 480.0, 0.075, 0.24),
            doubleArrayOf(0.43, 290.0, 580.0, 0.070, 0.22),
            doubleArrayOf(0.53, 330.0, 660.0, 0.065, 0.20),
            doubleArrayOf(0.63, 270.0, 540.0, 0.070, 0.18),
            doubleArrayOf(0.73, 370.0, 740.0, 0.060, 0.15)
        )
        for (b in sinkBubbles) {
            addBubbleChirp(buf, b[0], b[1], b[2], b[3], b[4])
        }

        return finalizeSamples(buf, masterGain = 0.96)
    }

    private fun synthDice(): ShortArray {
        val duration = 0.24
        val total = (SAMPLE_RATE * duration).toInt()
        val buf = DoubleArray(total)
        val rng = Random(404)
        val hits = doubleArrayOf(0.005, 0.078, 0.158)

        for (hitStart in hits) {
            val startIdx = (hitStart * SAMPLE_RATE).toInt()
            val len = (0.045 * SAMPLE_RATE).toInt()
            var pA = 0.0
            var pB = 0.0
            for (k in 0 until len) {
                val idx = startIdx + k
                if (idx >= total) break
                val dt = k.toDouble() / SAMPLE_RATE
                pA += 2.0 * PI * 1320.0 / SAMPLE_RATE
                pB += 2.0 * PI * 2480.0 / SAMPLE_RATE
                val click = (sin(pA) * 0.55 + sin(pB) * 0.35 + rng.nextDouble(-0.3, 0.3)) * exp(-dt * 95.0)
                buf[idx] += click * 0.7
            }
        }
        return finalizeSamples(buf, masterGain = 0.80)
    }

    private fun synthTap(): ShortArray {
        val duration = 0.065
        val total = (SAMPLE_RATE * duration).toInt()
        val buf = DoubleArray(total)
        var phase = 0.0
        for (i in 0 until total) {
            val t = i.toDouble() / SAMPLE_RATE
            val freq = 290.0 + 360.0 * exp(-t * 85.0)
            phase += 2.0 * PI * freq / SAMPLE_RATE
            buf[i] = sin(phase) * exp(-t * 62.0) * 0.65
        }
        return finalizeSamples(buf, masterGain = 0.72)
    }

    private fun synthVictory(): ShortArray {
        val duration = 0.76
        val total = (SAMPLE_RATE * duration).toInt()
        val buf = DoubleArray(total)
        val notes = arrayOf(
            doubleArrayOf(0.00, 0.16, 523.25),
            doubleArrayOf(0.14, 0.16, 659.25),
            doubleArrayOf(0.28, 0.16, 783.99),
            doubleArrayOf(0.42, 0.32, 1046.50)
        )
        for (n in notes) {
            addWarmTone(buf, n[0], n[1], n[2], 0.42)
        }
        return finalizeSamples(buf, masterGain = 0.85)
    }

    private fun synthDefeat(): ShortArray {
        val duration = 0.68
        val total = (SAMPLE_RATE * duration).toInt()
        val buf = DoubleArray(total)
        val notes = arrayOf(
            doubleArrayOf(0.00, 0.20, 392.00),
            doubleArrayOf(0.19, 0.20, 311.13),
            doubleArrayOf(0.38, 0.28, 261.63)
        )
        for (n in notes) {
            addWarmTone(buf, n[0], n[1], n[2], 0.42)
        }
        return finalizeSamples(buf, masterGain = 0.82)
    }

    private fun addBubbleChirp(
        buf: DoubleArray,
        startSec: Double,
        fStart: Double,
        fEnd: Double,
        durSec: Double,
        amp: Double
    ) {
        val sIdx = (startSec * SAMPLE_RATE).toInt()
        val count = (durSec * SAMPLE_RATE).toInt().coerceAtLeast(1)
        var phase = 0.0
        for (k in 0 until count) {
            val idx = sIdx + k
            if (idx !in buf.indices) continue
            val progress = k.toDouble() / count.toDouble()
            val freq = fStart + (fEnd - fStart) * (progress * progress)
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val window = sin(PI * progress)
            buf[idx] += sin(phase) * window * amp
        }
    }

    private fun addWarmTone(
        buf: DoubleArray,
        startSec: Double,
        durSec: Double,
        freq: Double,
        amp: Double
    ) {
        val sIdx = (startSec * SAMPLE_RATE).toInt()
        val count = (durSec * SAMPLE_RATE).toInt().coerceAtLeast(1)
        var phase = 0.0
        for (k in 0 until count) {
            val idx = sIdx + k
            if (idx !in buf.indices) continue
            val dt = k.toDouble() / SAMPLE_RATE
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val attack = (dt / 0.012).coerceAtMost(1.0)
            val decay = exp(-dt * 5.2)
            val sample = (sin(phase) * 0.75 + sin(phase * 2.0) * 0.20 + sin(phase * 3.0) * 0.05)
            buf[idx] += sample * attack * decay * amp
        }
    }

    private fun finalizeSamples(raw: DoubleArray, masterGain: Double): ShortArray {
        val out = ShortArray(raw.size)
        val fadeIn = 48
        val fadeOut = 160
        for (i in raw.indices) {
            var x = raw[i] * masterGain
            // Jemna saturace proti digitalnimu prebuzeni
            x = x / (1.0 + 0.38 * abs(x))
            if (i < fadeIn) {
                x *= i.toDouble() / fadeIn.toDouble()
            }
            if (i >= raw.size - fadeOut) {
                val rem = (raw.size - 1 - i).coerceAtLeast(0)
                x *= rem.toDouble() / fadeOut.toDouble()
            }
            val scaled = (x * 32760.0).toInt().coerceIn(-32767, 32767)
            out[i] = scaled.toShort()
        }
        return out
    }

    private fun encodeMono16BitWav(samples: ShortArray, sampleRate: Int): ByteArray {
        val dataSize = samples.size * 2
        val totalSize = 44 + dataSize
        val bytes = ByteArray(totalSize)

        fun writeAscii(offset: Int, text: String) {
            for (i in text.indices) {
                bytes[offset + i] = text[i].code.toByte()
            }
        }

        fun writeIntLE(offset: Int, value: Int) {
            bytes[offset] = (value and 0xFF).toByte()
            bytes[offset + 1] = ((value ushr 8) and 0xFF).toByte()
            bytes[offset + 2] = ((value ushr 16) and 0xFF).toByte()
            bytes[offset + 3] = ((value ushr 24) and 0xFF).toByte()
        }

        fun writeShortLE(offset: Int, value: Int) {
            bytes[offset] = (value and 0xFF).toByte()
            bytes[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        }

        writeAscii(0, "RIFF")
        writeIntLE(4, 36 + dataSize)
        writeAscii(8, "WAVE")
        writeAscii(12, "fmt ")
        writeIntLE(16, 16)
        writeShortLE(20, 1)
        writeShortLE(22, 1)
        writeIntLE(24, sampleRate)
        writeIntLE(28, sampleRate * 2)
        writeShortLE(32, 2)
        writeShortLE(34, 16)
        writeAscii(36, "data")
        writeIntLE(40, dataSize)

        var pos = 44
        for (s in samples) {
            val v = s.toInt()
            bytes[pos] = (v and 0xFF).toByte()
            bytes[pos + 1] = ((v ushr 8) and 0xFF).toByte()
            pos += 2
        }
        return bytes
    }
}
