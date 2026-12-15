package com.standbyme.app.plateforme

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.VibrationEffect
import android.os.VibratorManager
import com.standbyme.app.horloge.Sons
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/** Sonnerie du minuteur : les trois bips du HTML (880, 880, 1175 Hz) et une vibration. */
class SonsAndroid(context: Context) : Sons {
    private val vibreur = (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    private val taux = 44_100
    private val motif: ShortArray by lazy { construireMotif() }

    /** Une seule rafale de 0,61 s : bip à 0 s, 0,18 s et 0,36 s, chacun 0,25 s avec la même enveloppe que le HTML. */
    private fun construireMotif(): ShortArray {
        val total = (taux * 0.61).toInt()
        val buf = FloatArray(total)
        for ((freq, debut) in listOf(880.0 to 0.0, 880.0 to 0.18, 1175.0 to 0.36)) {
            val d0 = (debut * taux).toInt(); val n = (0.25 * taux).toInt()
            for (i in 0 until n) {
                val t = i.toDouble() / taux
                // montée exponentielle en 20 ms jusqu'à 0,35, puis descente jusqu'à 0,22 s
                val g = if (t < 0.02) 0.0001 * Math.pow(0.35 / 0.0001, t / 0.02)
                else if (t < 0.22) 0.35 * Math.pow(0.0001 / 0.35, (t - 0.02) / 0.20) else 0.0001
                val j = d0 + i
                if (j < total) buf[j] += (g * sin(2 * PI * freq * t)).toFloat()
            }
        }
        return ShortArray(total) { (min(1f, buf[it]).coerceAtLeast(-1f) * Short.MAX_VALUE).toInt().toShort() }
    }

    override fun sonnerie() {
        val m = motif
        Thread {
            runCatching {
                val piste = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(taux).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(m.size * 2).build()
                piste.write(m, 0, m.size)
                piste.play()
                Thread.sleep(700)
                piste.release()
            }
        }.start()
    }

    override fun vibrer(ms: Long) {
        runCatching { vibreur?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE)) }
    }
}
