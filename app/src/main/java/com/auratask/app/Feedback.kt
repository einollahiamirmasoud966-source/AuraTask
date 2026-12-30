package com.auratask.app

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

object Feedback {
    private fun tone(freqHz: Double, durationMs: Int, volume: Double = 0.25) {
        thread(isDaemon = true) {
            runCatching {
                val sampleRate = 22050
                val count = (sampleRate * durationMs / 1000.0).toInt().coerceAtLeast(1)
                val samples = ShortArray(count)
                for (i in 0 until count) {
                    val t = i.toDouble() / sampleRate
                    val env = exp(-4.0 * i / count)
                    val s = sin(2.0 * PI * freqHz * t) * env * volume
                    samples[i] = (s * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val fmt = AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
                val track = AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(fmt)
                    .setBufferSizeInBytes(samples.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(samples, 0, samples.size)
                track.play()
                Thread.sleep(durationMs.toLong() + 60L)
                track.stop()
                track.release()
            }
        }
    }

    fun chime() {
        tone(587.33, 180, 0.20) // D5
    }

    fun complete(context: Context, soundEnabled: Boolean) {
        if (soundEnabled) tone(783.99, 220, 0.22) // G5
        vibrate(context, 30L)
    }

    fun timerDone(context: Context, soundEnabled: Boolean) {
        if (soundEnabled) {
            thread(isDaemon = true) {
                tone(523.25, 220, 0.28) // C5
                Thread.sleep(190L)
                tone(659.25, 220, 0.28) // E5
                Thread.sleep(190L)
                tone(783.99, 360, 0.30) // G5
            }
        }
        vibrate(context, 280L)
    }

    @Suppress("DEPRECATION")
    fun vibrate(context: Context, ms: Long) {
        runCatching {
            val v = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (v != null && v.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    v.vibrate(ms)
                }
            }
        }
    }
}
