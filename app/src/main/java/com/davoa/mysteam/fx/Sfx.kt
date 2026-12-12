package com.davoa.mysteam.fx

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.davoa.mysteam.ui.theme.SoundKind
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Tiny synthesized UI sounds — no audio files, every sound is generated in code. */
object Sfx {
    private const val RATE = 22050
    private val tracks = HashMap<SoundKind, AudioTrack>()

    fun play(kind: SoundKind) {
        if (kind == SoundKind.NONE) return
        runCatching {
            val track = synchronized(tracks) { tracks.getOrPut(kind) { build(kind) } }
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.stop()
            track.reloadStaticData()
            track.play()
        }
    }

    private fun build(kind: SoundKind): AudioTrack {
        val pcm = synth(kind)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(pcm.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        track.write(pcm, 0, pcm.size)
        return track
    }

    private fun synth(kind: SoundKind): ShortArray {
        val (ms, volume) = when (kind) {
            SoundKind.BLIP -> 70 to 0.18f
            SoundKind.BEEP -> 45 to 0.12f
            SoundKind.TICK -> 25 to 0.20f
            SoundKind.CHIME -> 260 to 0.14f
            SoundKind.POP -> 60 to 0.22f
            SoundKind.SOFT -> 40 to 0.10f
            SoundKind.SYNTH -> 90 to 0.12f
            SoundKind.NONE -> 1 to 0f
        }
        val n = RATE * ms / 1000
        val out = ShortArray(n)
        for (i in 0 until n) {
            val t = i.toFloat() / RATE
            val k = i.toFloat() / n
            val s: Float = when (kind) {
                // NES-style square wave sliding up
                SoundKind.BLIP -> {
                    val f = 660f + 880f * k
                    if (sin(2 * PI * f * t) > 0) 1f else -1f
                }
                // terminal beep: pure high tone
                SoundKind.BEEP -> sin(2 * PI * 1800f * t).toFloat()
                // cyber click: filtered noise burst
                SoundKind.TICK -> (Random.nextFloat() * 2 - 1) * exp(-k * 9f)
                // winter bell: two sine partials with long decay
                SoundKind.CHIME -> (sin(2 * PI * 1318f * t) * 0.7 + sin(2 * PI * 2637f * t) * 0.3).toFloat()
                // comic pop: fast pitch drop
                SoundKind.POP -> sin(2 * PI * (900f - 700f * k) * t).toFloat()
                // glass tap: soft sine
                SoundKind.SOFT -> sin(2 * PI * 1046f * t).toFloat()
                // synthwave: detuned saws
                SoundKind.SYNTH -> {
                    val a = ((t * 440f) % 1f) * 2 - 1
                    val b = ((t * 443f) % 1f) * 2 - 1
                    (a + b) * 0.5f
                }
                SoundKind.NONE -> 0f
            }
            val attack = (i / (RATE * 0.004f)).coerceAtMost(1f)
            val decay = when (kind) {
                SoundKind.CHIME -> exp(-k * 4f)
                SoundKind.TICK -> 1f
                else -> 1f - k
            }
            out[i] = (s * attack * decay * volume * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }
}
