package com.lucastestlab.reignofchess.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Sound & music engine for Reign of Chess.
 *
 * Ready for custom epic crossing music:
 * Drop any MP3/WAV/OGG track at `app/src/main/res/raw/crossing_march.(mp3|wav|ogg)` and
 * this engine will automatically play it whenever pieces cross the board!
 * Until a custom file is added, it plays the built-in procedural royal soundtrack & SFX.
 */
class EpicSoundEngine(context: Context? = null) {

    private val appContext = context?.applicationContext

    @Volatile private var running = false
    @Volatile private var paused = false
    @Volatile private var muted = false
    @Volatile private var marchTargetIntensity = 0f

    @Volatile private var pendingSfxType = SFX_NONE
    @Volatile private var sfxTriggerCounter = 0

    private var workerThread: Thread? = null
    private var customCrossingPlayer: MediaPlayer? = null
    @Volatile private var hasCustomCrossingTrack = false

    init {
        initCustomCrossingTrackIfPresent()
    }

    @SuppressLint("DiscouragedApi")
    private fun initCustomCrossingTrackIfPresent() {
        val ctx = appContext ?: return
        val resId = ctx.resources.getIdentifier("crossing_march", "raw", ctx.packageName)
        if (resId == 0) return
        try {
            customCrossingPlayer = MediaPlayer.create(ctx, resId)?.apply {
                isLooping = true
                setVolume(0.95f, 0.95f)
            }
            hasCustomCrossingTrack = customCrossingPlayer != null
        } catch (_: Throwable) {
            hasCustomCrossingTrack = false
        }
    }

    fun setMuted(isMuted: Boolean) {
        muted = isMuted
        if (isMuted) {
            pauseCustomCrossingPlayer()
        } else if (marchTargetIntensity > 0.5f && !paused) {
            playCustomCrossingPlayer()
        }
    }

    fun setMarchActive(active: Boolean) {
        marchTargetIntensity = if (active) 1f else 0f
        if (hasCustomCrossingTrack) {
            if (active && !muted && !paused) {
                playCustomCrossingPlayer()
            } else {
                pauseCustomCrossingPlayer()
            }
        }
    }

    private fun playCustomCrossingPlayer() {
        try {
            val player = customCrossingPlayer ?: return
            if (!player.isPlaying) {
                player.seekTo(0)
                player.start()
            }
        } catch (_: Throwable) {
            // Ignore playback state races
        }
    }

    private fun pauseCustomCrossingPlayer() {
        try {
            val player = customCrossingPlayer ?: return
            if (player.isPlaying) {
                player.pause()
            }
        } catch (_: Throwable) {
            // Ignore playback state races
        }
    }

    fun playSelectChime() {
        pendingSfxType = SFX_SELECT
        sfxTriggerCounter++
    }

    fun playConfirmFanfare() {
        pendingSfxType = SFX_CONFIRM
        sfxTriggerCounter++
    }

    fun playCaptureClash() {
        pendingSfxType = SFX_CAPTURE
        sfxTriggerCounter++
    }

    fun playVictoryFanfare() {
        pendingSfxType = SFX_VICTORY
        sfxTriggerCounter++
    }

    fun start() {
        if (running) {
            paused = false
            return
        }
        running = true
        paused = false
        workerThread = Thread(::audioLoop, "ReignOfChessAudio").apply {
            isDaemon = true
            start()
        }
    }

    fun pause() {
        paused = true
        pauseCustomCrossingPlayer()
    }

    fun resume() {
        paused = false
        if (hasCustomCrossingTrack && marchTargetIntensity > 0.5f && !muted) {
            playCustomCrossingPlayer()
        }
    }

    fun stop() {
        running = false
        workerThread?.interrupt()
        workerThread = null
        try {
            customCrossingPlayer?.release()
        } catch (_: Throwable) {
            // Ignore teardown errors
        }
        customCrossingPlayer = null
    }

    private fun audioLoop() {
        val sampleRate = 22050
        val chunkSamples = 1024
        val minBufBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(chunkSamples * 2)

        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBufBytes * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (_: Throwable) {
            return
        }

        val pcm = ShortArray(chunkSamples)
        var sampleIndex = 0L
        var marchIntensity = 0f
        var lastSfxCounter = 0
        var activeSfx = SFX_NONE
        var sfxAgeSec = 10f

        // Royal D-minor chord progression (root, fifth, octave, third) in Hz:
        // Dm -> Bb -> C -> A -> Dm -> F -> C -> Gm
        val chords = arrayOf(
            floatArrayOf(146.83f, 220.00f, 293.66f, 349.23f, 440.00f), // Dm
            floatArrayOf(116.54f, 174.61f, 233.08f, 293.66f, 349.23f), // Bb
            floatArrayOf(130.81f, 196.00f, 261.63f, 329.63f, 392.00f), // C
            floatArrayOf(110.00f, 164.81f, 220.00f, 277.18f, 329.63f), // A
            floatArrayOf(146.83f, 220.00f, 293.66f, 349.23f, 440.00f), // Dm
            floatArrayOf(174.61f, 220.00f, 261.63f, 349.23f, 523.25f), // F
            floatArrayOf(130.81f, 196.00f, 261.63f, 329.63f, 493.88f), // Cmaj7
            floatArrayOf(98.00f,  146.83f, 196.00f, 233.08f, 293.66f)  // Gm
        )

        val twoPi = (2.0 * PI).toFloat()
        val invSr = 1f / sampleRate

        try {
            track.play()
            while (running) {
                if (paused) {
                    Thread.sleep(60)
                    continue
                }

                val currentCounter = sfxTriggerCounter
                if (currentCounter != lastSfxCounter) {
                    lastSfxCounter = currentCounter
                    activeSfx = pendingSfxType
                    sfxAgeSec = 0f
                }

                val targetMarch = marchTargetIntensity
                val isMuted = muted

                for (i in 0 until chunkSamples) {
                    val t = sampleIndex * invSr
                    sampleIndex++

                    // Smoothly swell music intensity during confirmed piece marches
                    marchIntensity += (targetMarch - marchIntensity) * 0.00045f

                    if (isMuted) {
                        pcm[i] = 0
                        sfxAgeSec += invSr
                        continue
                    }

                    // 2.4 seconds per bar (majestic royal tempo)
                    val barDuration = 2.4f
                    val totalBars = t / barDuration
                    val chordIdx = totalBars.toInt() % chords.size
                    val barFrac = totalBars - totalBars.toInt()
                    val chord = chords[chordIdx]

                    // 1. Warm cello/string ensemble pad (fundamental + gentle 2nd harmonic)
                    val bassFreq = chord[0] * 0.5f
                    val pad = (
                        sin(twoPi * bassFreq * t) * 0.34f +
                        sin(twoPi * chord[0] * t) * 0.22f +
                        sin(twoPi * chord[1] * t) * 0.16f +
                        sin(twoPi * chord[3] * t) * 0.12f
                    ) * (0.28f + 0.22f * marchIntensity)

                    // 2. Plucked royal harp arpeggio (6 notes per bar)
                    val arpSteps = 6
                    val arpPos = barFrac * arpSteps
                    val arpIdx = arpPos.toInt().coerceIn(0, arpSteps - 1)
                    val arpLocalT = (arpPos - arpIdx) * (barDuration / arpSteps)
                    val harpNote = chord[arpIdx % chord.size] * (if (arpIdx == 5) 2f else 1f)
                    val harpEnv = exp(-arpLocalT * 6.5f)
                    val harp = (
                        sin(twoPi * harpNote * t) +
                        0.35f * sin(twoPi * harpNote * 2f * t)
                    ) * harpEnv * (0.14f + 0.08f * marchIntensity)

                    // 3. Epic brass horn & marching timpani drum during confirmed moves
                    //    (automatically bypassed & background ducked once custom res/raw/crossing_march is added!)
                    val customDuck = if (hasCustomCrossingTrack) (1f - marchIntensity * 0.90f) else 1f
                    var epicMarch = 0f
                    if (!hasCustomCrossingTrack && marchIntensity > 0.02f) {
                        // Heroic brass fifth & octave swell (softly saturated harmonics)
                        val brassRaw =
                            sin(twoPi * chord[2] * t) * 0.55f +
                            sin(twoPi * chord[4] * t) * 0.45f +
                            sin(twoPi * chord[2] * 2f * t) * 0.28f
                        val brass = tanh(brassRaw * 1.4f) * 0.24f * marchIntensity

                        // Deep orchestral timpani beat every 0.4s
                        val beatT = t % 0.40f
                        val timpaniFreq = 78f + 42f * exp(-beatT * 18f)
                        val timpaniEnv = exp(-beatT * 9.5f)
                        val timpani = sin(twoPi * timpaniFreq * beatT) * timpaniEnv * 0.32f * marchIntensity

                        epicMarch = brass + timpani
                    }

                    // 4. Short clean sound effects
                    var sfx = 0f
                    if (activeSfx != SFX_NONE && sfxAgeSec < 0.85f) {
                        sfx = when (activeSfx) {
                            SFX_SELECT -> {
                                val env = exp(-sfxAgeSec * 14f)
                                sin(twoPi * 587.33f * sfxAgeSec) * env * 0.20f
                            }
                            SFX_CONFIRM -> {
                                val env = exp(-sfxAgeSec * 5.2f)
                                (sin(twoPi * 440f * sfxAgeSec) + sin(twoPi * 587.33f * sfxAgeSec)) * env * 0.18f
                            }
                            SFX_CAPTURE -> {
                                val env = exp(-sfxAgeSec * 7.5f)
                                val thudFreq = 110f * exp(-sfxAgeSec * 6f) + 55f
                                (sin(twoPi * thudFreq * sfxAgeSec) + 0.4f * sin(twoPi * 311f * sfxAgeSec)) * env * 0.28f
                            }
                            SFX_VICTORY -> {
                                val step = (sfxAgeSec / 0.18f).toInt().coerceIn(0, 3)
                                val noteFreq = when (step) {
                                    0 -> 440f
                                    1 -> 554.37f
                                    2 -> 659.25f
                                    else -> 880f
                                }
                                val env = exp(-((sfxAgeSec % 0.18f)) * 5.5f)
                                sin(twoPi * noteFreq * sfxAgeSec) * env * 0.24f
                            }
                            else -> 0f
                        }
                        sfxAgeSec += invSr
                    }

                    val mixed = tanh(((pad + harp) * customDuck + epicMarch + sfx) * 1.1f) * 0.58f
                    pcm[i] = (mixed * 32767f).toInt().coerceIn(-32767, 32767).toShort()
                }

                track.write(pcm, 0, chunkSamples)
            }
        } catch (_: InterruptedException) {
            // Normal stop
        } catch (_: Throwable) {
            // Ignore audio device teardown errors
        } finally {
            try {
                track.stop()
                track.release()
            } catch (_: Throwable) {
                // Ignore
            }
        }
    }

    companion object {
        private const val SFX_NONE = 0
        private const val SFX_SELECT = 1
        private const val SFX_CONFIRM = 2
        private const val SFX_CAPTURE = 3
        private const val SFX_VICTORY = 4
    }
}
