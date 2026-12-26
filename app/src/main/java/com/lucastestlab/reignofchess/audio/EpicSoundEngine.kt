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
 * Custom track hooks (drop MP3/WAV/OGG into `app/src/main/res/raw/`):
 * - `piece_track` (or legacy `crossing_march`): plays automatically while a piece marches across the board.
 * - `combat_track`: plays automatically when Combat Mode cuts to the weapon duel.
 *
 * When custom files are present, their durations are exposed via [pieceTrackDurationMs] and
 * [combatTrackDurationMs] so the 3D walk and combat cinematics can adapt to your soundtrack.
 * Until custom files are added, the engine plays the built-in procedural royal soundtrack & SFX.
 */
class EpicSoundEngine(context: Context? = null) {

    private val appContext = context?.applicationContext

    @Volatile private var running = false
    @Volatile private var paused = false
    @Volatile private var muted = false
    @Volatile private var marchTargetIntensity = 0f
    @Volatile private var combatTargetIntensity = 0f

    @Volatile private var pendingSfxType = SFX_NONE
    @Volatile private var sfxTriggerCounter = 0

    private var workerThread: Thread? = null

    private var pieceTrackPlayer: MediaPlayer? = null
    private var combatTrackPlayer: MediaPlayer? = null

    @Volatile private var hasPieceTrack = false
    @Volatile private var hasCombatTrack = false

    @Volatile var pieceTrackDurationMs: Long? = null
        private set

    @Volatile var combatTrackDurationMs: Long? = null
        private set

    init {
        initCustomTracksIfPresent()
    }

    @SuppressLint("DiscouragedApi")
    private fun initCustomTracksIfPresent() {
        val ctx = appContext ?: return

        // Prefer `res/raw/piece_track`, falling back to `res/raw/crossing_march` for backwards compatibility
        val pieceResId = ctx.resources.getIdentifier("piece_track", "raw", ctx.packageName)
            .takeIf { it != 0 }
            ?: ctx.resources.getIdentifier("crossing_march", "raw", ctx.packageName)

        if (pieceResId != 0) {
            try {
                pieceTrackPlayer = MediaPlayer.create(ctx, pieceResId)?.apply {
                    isLooping = true
                    setVolume(0.95f, 0.95f)
                    val dur = duration.toLong()
                    if (dur > 0L) {
                        pieceTrackDurationMs = dur
                    }
                }
                hasPieceTrack = pieceTrackPlayer != null
            } catch (_: Throwable) {
                hasPieceTrack = false
            }
        }

        val combatResId = ctx.resources.getIdentifier("combat_track", "raw", ctx.packageName)
        if (combatResId != 0) {
            try {
                combatTrackPlayer = MediaPlayer.create(ctx, combatResId)?.apply {
                    isLooping = true
                    setVolume(0.98f, 0.98f)
                    val dur = duration.toLong()
                    if (dur > 0L) {
                        combatTrackDurationMs = dur
                    }
                }
                hasCombatTrack = combatTrackPlayer != null
            } catch (_: Throwable) {
                hasCombatTrack = false
            }
        }
    }

    fun setMuted(isMuted: Boolean) {
        muted = isMuted
        if (isMuted) {
            pausePlayer(pieceTrackPlayer)
            pausePlayer(combatTrackPlayer)
        } else if (!paused) {
            if (combatTargetIntensity > 0.5f && hasCombatTrack) {
                playPlayer(combatTrackPlayer, restart = false)
            } else if (marchTargetIntensity > 0.5f && hasPieceTrack) {
                playPlayer(pieceTrackPlayer, restart = false)
            }
        }
    }

    fun setMarchActive(active: Boolean) {
        marchTargetIntensity = if (active) 1f else 0f
        if (hasPieceTrack) {
            if (active && combatTargetIntensity < 0.5f && !muted && !paused) {
                playPlayer(pieceTrackPlayer, restart = true)
            } else {
                pausePlayer(pieceTrackPlayer)
            }
        }
    }

    fun setCombatMusicActive(active: Boolean) {
        combatTargetIntensity = if (active) 1f else 0f
        if (active) {
            pausePlayer(pieceTrackPlayer)
            if (hasCombatTrack && !muted && !paused) {
                playPlayer(combatTrackPlayer, restart = true)
            }
        } else {
            pausePlayer(combatTrackPlayer)
        }
    }

    private fun playPlayer(player: MediaPlayer?, restart: Boolean) {
        try {
            val mp = player ?: return
            if (restart) {
                mp.seekTo(0)
            }
            if (!mp.isPlaying) {
                mp.start()
            }
        } catch (_: Throwable) {
            // Ignore playback state races
        }
    }

    private fun pausePlayer(player: MediaPlayer?) {
        try {
            val mp = player ?: return
            if (mp.isPlaying) {
                mp.pause()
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
        pausePlayer(pieceTrackPlayer)
        pausePlayer(combatTrackPlayer)
    }

    fun resume() {
        paused = false
        if (!muted) {
            if (hasCombatTrack && combatTargetIntensity > 0.5f) {
                playPlayer(combatTrackPlayer, restart = false)
            } else if (hasPieceTrack && marchTargetIntensity > 0.5f) {
                playPlayer(pieceTrackPlayer, restart = false)
            }
        }
    }

    fun stop() {
        running = false
        workerThread?.interrupt()
        workerThread = null
        try {
            pieceTrackPlayer?.release()
        } catch (_: Throwable) {
            // Ignore teardown errors
        }
        try {
            combatTrackPlayer?.release()
        } catch (_: Throwable) {
            // Ignore teardown errors
        }
        pieceTrackPlayer = null
        combatTrackPlayer = null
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
        var combatIntensity = 0f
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
                val targetCombat = combatTargetIntensity
                val isMuted = muted

                for (i in 0 until chunkSamples) {
                    val t = sampleIndex * invSr
                    sampleIndex++

                    // Smoothly swell music intensity during confirmed piece marches & combat duels
                    marchIntensity += (targetMarch - marchIntensity) * 0.00045f
                    combatIntensity += (targetCombat - combatIntensity) * 0.00085f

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

                    // 1. Warm cello/string ensemble pad
                    val bassFreq = chord[0] * 0.5f
                    val actionBoost = maxOf(marchIntensity, combatIntensity)
                    val pad = (
                        sin(twoPi * bassFreq * t) * 0.34f +
                        sin(twoPi * chord[0] * t) * 0.22f +
                        sin(twoPi * chord[1] * t) * 0.16f +
                        sin(twoPi * chord[3] * t) * 0.12f
                    ) * (0.28f + 0.22f * actionBoost)

                    // 2. Plucked royal harp arpeggio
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

                    // Duck procedural background whenever a custom raw track is actively playing
                    val customActive = (hasPieceTrack && marchIntensity > 0.05f && combatIntensity < 0.5f) ||
                        (hasCombatTrack && combatIntensity > 0.05f)
                    val customDuck = if (customActive) (1f - actionBoost * 0.90f) else 1f

                    // 3. Epic brass & timpani swell during walk / combat (when custom tracks are not present)
                    var epicScore = 0f
                    if (!hasPieceTrack && marchIntensity > 0.02f) {
                        val brassRaw =
                            sin(twoPi * chord[2] * t) * 0.55f +
                            sin(twoPi * chord[4] * t) * 0.45f +
                            sin(twoPi * chord[2] * 2f * t) * 0.28f
                        val brass = tanh(brassRaw * 1.4f) * 0.24f * marchIntensity

                        val beatT = t % 0.40f
                        val timpaniFreq = 78f + 42f * exp(-beatT * 18f)
                        val timpaniEnv = exp(-beatT * 9.5f)
                        val timpani = sin(twoPi * timpaniFreq * beatT) * timpaniEnv * 0.32f * marchIntensity

                        epicScore += brass + timpani
                    }
                    if (!hasCombatTrack && combatIntensity > 0.02f) {
                        // Faster tense war-drums & fierce horn fifths for Combat Mode!
                        val warBeatT = t % 0.24f
                        val warDrumFreq = 92f + 56f * exp(-warBeatT * 22f)
                        val warDrumEnv = exp(-warBeatT * 12f)
                        val warDrum = sin(twoPi * warDrumFreq * warBeatT) * warDrumEnv * 0.38f * combatIntensity

                        val hornRaw =
                            sin(twoPi * chord[1] * t) * 0.55f +
                            sin(twoPi * chord[2] * 1.5f * t) * 0.45f
                        val warHorn = tanh(hornRaw * 1.6f) * 0.26f * combatIntensity

                        epicScore += warDrum + warHorn
                    }

                    // 4. Crisp sound effects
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
                                (sin(twoPi * thudFreq * sfxAgeSec) + 0.45f * sin(twoPi * 311f * sfxAgeSec)) * env * 0.30f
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

                    val mixed = tanh(((pad + harp) * customDuck + epicScore + sfx) * 1.1f) * 0.58f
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
