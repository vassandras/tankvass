package hu.maus145.dashboard.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * 100%-ban offline PCM hangeffektus-szintetizátor a Szimulátor módhoz (lövés, géppuska, riasztás).
 */
class SimulatorAudioEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val sampleRate = 22050

    @Volatile
    var volume: Float = 0.6f

    fun playCannonBoom() {
        scope.launch {
            val count = (sampleRate * 0.36f).toInt()
            val pcm = ShortArray(count)
            var phase = 0.0
            for (i in 0 until count) {
                val t = i.toFloat() / sampleRate
                val freq = 135.0 * exp(-t * 5.2) + 38.0
                phase += 2.0 * PI * freq / sampleRate
                val thump = sin(phase) * exp(-t * 6.0)
                val blast = (Random.nextDouble(-1.0, 1.0)) * exp(-t * 14.0) * 0.65
                val sample = ((thump * 0.85 + blast) * Short.MAX_VALUE).toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                pcm[i] = sample.toShort()
            }
            playPcm(pcm)
        }
    }

    fun playMgBurst() {
        scope.launch {
            val count = (sampleRate * 0.19f).toInt()
            val pcm = ShortArray(count)
            val period = (sampleRate * 0.062f).toInt()
            for (i in 0 until count) {
                val inPulse = i % period
                val pt = inPulse.toFloat() / sampleRate
                val env = exp(-pt * 48.0)
                val tone = sin(2.0 * PI * 420.0 * pt) * 0.4 + Random.nextDouble(-1.0, 1.0) * 0.6
                val sample = (tone * env * 0.8 * Short.MAX_VALUE).toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                pcm[i] = sample.toShort()
            }
            playPcm(pcm)
        }
    }

    fun playAlarmBeep(critical: Boolean) {
        scope.launch {
            val count = (sampleRate * 0.24f).toInt()
            val pcm = ShortArray(count)
            val f1 = if (critical) 1180.0 else 860.0
            val f2 = if (critical) 880.0 else 680.0
            val half = count / 2
            for (i in 0 until count) {
                val t = i.toFloat() / sampleRate
                val freq = if (i < half) f1 else f2
                val sample = (sin(2.0 * PI * freq * t) * 0.42 * Short.MAX_VALUE).toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                pcm[i] = sample.toShort()
            }
            playPcm(pcm)
        }
    }

    private fun playPcm(pcm: ShortArray) {
        var track: AudioTrack? = null
        try {
            val bufBytes = pcm.size * 2
            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(bufBytes)
                .build()

            track.setVolume(volume)
            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep((pcm.size * 1000L) / sampleRate + 30L)
        } catch (e: Exception) {
            Log.w("SimulatorAudioEngine", "Szimulátor hanglejátszás sikertelen: ${e.message}")
        } finally {
            try {
                track?.stop()
                track?.release()
            } catch (e: Exception) {
                Log.w("SimulatorAudioEngine", "AudioTrack lezárási hiba: ${e.message}")
            }
        }
    }
}
