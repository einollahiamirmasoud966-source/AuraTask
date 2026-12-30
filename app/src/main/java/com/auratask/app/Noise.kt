package com.auratask.app

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.concurrent.thread
import kotlin.math.sin
import kotlin.random.Random

class NoisePlayer {
    @Volatile var mode: Int = 0 // 0=off, 1=rain, 2=brown, 3=wind
    @Volatile var volume: Float = 0.5f
    @Volatile private var running = false
    private var worker: Thread? = null

    fun start(newMode: Int) {
        mode = newMode
        if (newMode == 0) {
            stop()
            return
        }
        if (running) return
        running = true
        worker = thread(isDaemon = true, name = "AuraNoise") { loop() }
    }

    fun stop() {
        running = false
        val t = worker
        worker = null
        runCatching { t?.join(150L) }
    }

    private fun loop() {
        val sampleRate = 22050
        val bufSamples = 2048
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(bufSamples * 2)

        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull() ?: return

        val buf = ShortArray(bufSamples)
        var brown = 0.0
        var lp = 0.0
        var phase = 0.0
        val rng = Random(System.currentTimeMillis())

        try {
            track.play()
            while (running && mode != 0) {
                val vol = volume.coerceIn(0f, 1f) * 0.45
                val curMode = mode
                for (i in 0 until bufSamples) {
                    val white = rng.nextDouble(-1.0, 1.0)
                    val sample = when (curMode) {
                        1 -> { // Rain: soft filtered pink-ish noise + subtle drops
                            lp = lp * 0.80 + white * 0.20
                            val drop = if (rng.nextInt(1200) == 0) rng.nextDouble(-0.9, 0.9) else 0.0
                            (lp * 0.85 + drop * 0.35)
                        }
                        2 -> { // Brown noise
                            brown = (brown + 0.03 * white).coerceIn(-1.0, 1.0)
                            brown * 0.95
                        }
                        3 -> { // Soft wind: slow amplitude-modulated low-pass noise
                            phase += 0.00018
                            val swell = 0.55 + 0.45 * sin(phase)
                            lp = lp * 0.93 + white * 0.07
                            lp * swell * 1.4
                        }
                        else -> 0.0
                    }
                    buf[i] = (sample * vol * Short.MAX_VALUE)
                        .toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        .toShort()
                }
                track.write(buf, 0, buf.size)
            }
        } catch (_: Throwable) {
        } finally {
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }
}
