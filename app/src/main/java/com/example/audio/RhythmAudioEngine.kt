package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.os.Build
import com.example.model.GameSettings
import com.example.model.SongEntry
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/**
 * Crash-safe, audio-clock-driven multi-stem audio engine.
 * - For built-in songs: mixes backing + guitar stems in real time into a single MODE_STREAM
 *   AudioTrack (works on every device & emulator with zero static buffer-size failures and
 *   zero inter-stem drift). Clock is derived directly from frames written/played.
 * - For imported Clone Hero songs (.ogg, .mp3, .opus, .wav): synchronizes one MediaPlayer per stem
 *   and tracks elapsed playback via the master MediaPlayer clock smoothed with monotonic nanoTime().
 * - If an imported song has no playable audio stems, falls back smoothly to a monotonic clock so
 *   gameplay never freezes at 0.0s.
 */
class RhythmAudioEngine {

    private var synthTrack: AudioTrack? = null
    private var synthBackingPcm: ShortArray? = null
    private var synthGuitarPcm: ShortArray? = null
    private var synthSampleRate: Int = BuiltInSongLibrary.SAMPLE_RATE
    private var synthTotalFrames: Int = 0
    @Volatile private var synthCursorFrame: Double = 0.0
    @Volatile private var synthStreamThread: Thread? = null
    @Volatile private var synthStopRequested: Boolean = false
    @Volatile private var synthPlaybackBaseFrame: Double = 0.0
    @Volatile private var synthHeadOffsetFrames: Long = 0L
    @Volatile private var synthStartNano: Long = 0L
    @Volatile private var synthRateAtStart: Float = 1.0f

    private val stemPlayers = mutableListOf<Pair<String, MediaPlayer>>()
    private var masterPlayer: MediaPlayer? = null

    private var isUsingSynth = false
    private var isUsingFallbackClock = false
    @Volatile private var isPlaying = false
    private var durationSec = 0.0

    private var lastAnchorAudioMs = 0L
    private var lastAnchorNano = 0L
    private var pausedPositionSec = 0.0
    @Volatile private var guitarActiveGain = 1.0f
    @Volatile private var currentSettings = GameSettings()
    private var lastSyncCheckNano = 0L

    fun loadBuiltIn(stems: BuiltInSongLibrary.SynthesizedStems, durationSec: Double, settings: GameSettings) {
        release()
        isUsingSynth = true
        isUsingFallbackClock = false
        this.durationSec = durationSec
        this.currentSettings = settings
        this.synthSampleRate = stems.sampleRate
        this.synthBackingPcm = stems.backingPcm
        this.synthGuitarPcm = stems.guitarPcm
        this.synthTotalFrames = minOf(stems.backingPcm.size, stems.guitarPcm.size)
        this.synthCursorFrame = 0.0
        this.synthPlaybackBaseFrame = 0.0
        this.synthHeadOffsetFrames = 0L
        this.synthRateAtStart = settings.cheats.songSpeed.coerceIn(0.5f, 1.5f)
        this.pausedPositionSec = 0.0
        this.guitarActiveGain = 1.0f

        synthTrack = createStreamTrack(stems.sampleRate)
    }

    fun loadImported(song: SongEntry, durationSec: Double, settings: GameSettings): Boolean {
        release()
        isUsingSynth = false
        this.durationSec = durationSec
        this.currentSettings = settings
        this.pausedPositionSec = 0.0
        this.guitarActiveGain = 1.0f

        if (song.audioStems.isEmpty()) {
            isUsingFallbackClock = true
            return false
        }

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        var maxDurMs = 0L
        for ((stemName, path) in song.audioStems) {
            try {
                val mp = MediaPlayer().apply {
                    setAudioAttributes(attrs)
                    setDataSource(path)
                    prepare()
                }
                if (mp.duration > maxDurMs) maxDurMs = mp.duration.toLong()
                stemPlayers.add(stemName to mp)
            } catch (_: Exception) {
                // Skip unreadable stem cleanly
            }
        }

        if (stemPlayers.isEmpty()) {
            isUsingFallbackClock = true
            return false
        }
        isUsingFallbackClock = false
        masterPlayer = stemPlayers.firstOrNull { it.first == "song" }?.second
            ?: stemPlayers.first().second
        if (maxDurMs > 1000L) {
            this.durationSec = maxOf(this.durationSec, maxDurMs / 1000.0)
        }
        applyVolumes()
        applyPlaybackSpeed()
        return true
    }

    private fun createStreamTrack(sampleRate: Int): AudioTrack? {
        return runCatching {
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)
            val bufBytes = (minBuf * 2).coerceAtLeast(8192)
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
                .setBufferSizeInBytes(bufBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull()
    }

    fun start() {
        if (isPlaying) return
        isPlaying = true
        val nowNano = System.nanoTime()

        if (isUsingSynth) {
            val track = synthTrack
            if (track == null || synthBackingPcm == null || synthGuitarPcm == null) {
                isUsingFallbackClock = true
                lastAnchorNano = nowNano
                lastAnchorAudioMs = (pausedPositionSec * 1000.0).toLong()
                return
            }
            isUsingFallbackClock = false
            synthStopRequested = false
            synthStartNano = nowNano
            synthHeadOffsetFrames = (track.playbackHeadPosition.toLong() and 0xFFFFFFFFL)
            synthPlaybackBaseFrame = synthCursorFrame
            synthRateAtStart = currentSettings.cheats.songSpeed.coerceIn(0.5f, 1.5f)
            runCatching { track.play() }
            startSynthPumpThread(track)
        } else if (isUsingFallbackClock) {
            lastAnchorAudioMs = (pausedPositionSec * 1000.0).toLong()
            lastAnchorNano = nowNano
        } else {
            stemPlayers.forEach { (_, mp) ->
                runCatching { mp.start() }
            }
            applyPlaybackSpeed()
            lastAnchorAudioMs = masterPlayer?.currentPosition?.toLong() ?: (pausedPositionSec * 1000.0).toLong()
            lastAnchorNano = nowNano
            lastSyncCheckNano = nowNano
        }
    }

    private fun startSynthPumpThread(track: AudioTrack) {
        stopSynthPumpThread()
        val back = synthBackingPcm ?: return
        val gtr = synthGuitarPcm ?: return
        val chunkFrames = 1024
        val mixBuf = ShortArray(chunkFrames)

        synthStreamThread = thread(start = true, name = "FretPulseAudioMix", priority = Thread.MAX_PRIORITY - 1) {
            while (!synthStopRequested && isPlaying) {
                var pos = synthCursorFrame
                if (pos >= synthTotalFrames) {
                    break
                }
                val s = currentSettings
                val speed = s.cheats.songSpeed.coerceIn(0.5f, 1.5f).toDouble()
                val master = s.masterVolume.coerceIn(0f, 1f)
                val backGain = master * s.songStemVolume.coerceIn(0f, 1f)
                val gtrGain = master * s.guitarStemVolume.coerceIn(0f, 1f) * guitarActiveGain

                var count = 0
                while (count < chunkFrames && pos < synthTotalFrames) {
                    val idx = pos.toInt().coerceIn(0, synthTotalFrames - 1)
                    val mixed = (back[idx] * backGain) + (gtr[idx] * gtrGain)
                    mixBuf[count] = mixed.toInt().coerceIn(-32767, 32767).toShort()
                    pos += speed
                    count++
                }
                if (count == 0) break
                val written = runCatching { track.write(mixBuf, 0, count) }.getOrDefault(-1)
                if (written <= 0) {
                    if (synthStopRequested || !isPlaying) break
                    Thread.yield()
                } else {
                    synthCursorFrame = (synthCursorFrame + written * speed).coerceAtMost(synthTotalFrames.toDouble())
                }
            }
        }
    }

    private fun stopSynthPumpThread() {
        synthStopRequested = true
        val t = synthStreamThread
        synthStreamThread = null
        if (t != null && t !== Thread.currentThread()) {
            runCatching { t.join(250) }
        }
    }

    fun pause() {
        if (!isPlaying) return
        pausedPositionSec = getPositionSeconds()
        isPlaying = false
        if (isUsingSynth) {
            stopSynthPumpThread()
            runCatching { synthTrack?.pause() }
            runCatching { synthTrack?.flush() }
            // Keep synthCursorFrame aligned to exact heard position
            synthCursorFrame = (pausedPositionSec * synthSampleRate).coerceIn(0.0, synthTotalFrames.toDouble())
        } else if (!isUsingFallbackClock) {
            stemPlayers.forEach { (_, mp) ->
                runCatching { if (mp.isPlaying) mp.pause() }
            }
        }
    }

    fun restart() {
        pause()
        pausedPositionSec = 0.0
        guitarActiveGain = 1.0f
        if (isUsingSynth) {
            synthCursorFrame = 0.0
            synthPlaybackBaseFrame = 0.0
            synthHeadOffsetFrames = 0L
            runCatching {
                synthTrack?.stop()
                synthTrack?.flush()
            }
        } else if (isUsingFallbackClock) {
            lastAnchorAudioMs = 0L
            lastAnchorNano = System.nanoTime()
        } else {
            stemPlayers.forEach { (_, mp) ->
                runCatching { mp.seekTo(0) }
            }
            lastAnchorAudioMs = 0L
            lastAnchorNano = System.nanoTime()
        }
        applyVolumes()
        applyPlaybackSpeed()
    }

    fun setGuitarMuted(muted: Boolean) {
        val target = if (muted) 0.22f else 1.0f
        if (abs(guitarActiveGain - target) > 0.01f) {
            guitarActiveGain = target
            if (!isUsingSynth && !isUsingFallbackClock) {
                applyVolumes()
            }
        }
    }

    fun updateSettings(settings: GameSettings) {
        val prevSpeed = currentSettings.cheats.songSpeed
        currentSettings = settings
        if (!isUsingSynth && !isUsingFallbackClock) {
            applyVolumes()
            if (abs(settings.cheats.songSpeed - prevSpeed) > 0.01f) {
                applyPlaybackSpeed()
            }
        } else if (isUsingSynth && isPlaying && abs(settings.cheats.songSpeed - prevSpeed) > 0.01f) {
            val posSec = getPositionSeconds()
            synthPlaybackBaseFrame = (posSec * synthSampleRate).coerceIn(0.0, synthTotalFrames.toDouble())
            synthHeadOffsetFrames = synthTrack?.let { it.playbackHeadPosition.toLong() and 0xFFFFFFFFL } ?: 0L
            synthRateAtStart = settings.cheats.songSpeed.coerceIn(0.5f, 1.5f)
            synthStartNano = System.nanoTime()
        }
    }

    private fun applyPlaybackSpeed() {
        val speed = currentSettings.cheats.songSpeed.coerceIn(0.5f, 1.5f)
        for ((_, mp) in stemPlayers) {
            runCatching {
                val params = mp.playbackParams
                params.speed = speed
                mp.playbackParams = params
                if (!isPlaying && mp.isPlaying) {
                    mp.pause()
                }
            }
        }
    }

    private fun applyVolumes() {
        val master = currentSettings.masterVolume.coerceIn(0f, 1f)
        for ((stemName, mp) in stemPlayers) {
            val stemGain = when {
                stemName == "guitar" -> currentSettings.guitarStemVolume * guitarActiveGain
                stemName.startsWith("drums") || stemName == "bass" -> currentSettings.drumsStemVolume
                else -> currentSettings.songStemVolume
            }
            val v = (master * stemGain).coerceIn(0f, 1f)
            runCatching { mp.setVolume(v, v) }
        }
    }

    /**
     * Authoritative song position in seconds, driven strictly by hardware audio playback
     * (with monotonic fallback only when no playable audio file exists).
     */
    fun getPositionSeconds(): Double {
        if (!isPlaying) return pausedPositionSec
        if (isUsingFallbackClock) {
            val speed = currentSettings.cheats.songSpeed.coerceIn(0.5f, 1.5f).toDouble()
            val elapsedMs = ((System.nanoTime() - lastAnchorNano) / 1_000_000L).coerceAtLeast(0L)
            return ((lastAnchorAudioMs + elapsedMs * speed) / 1000.0).coerceIn(0.0, durationSec + 2.0)
        }
        return if (isUsingSynth) {
            val track = synthTrack ?: return pausedPositionSec
            val headFrames = (track.playbackHeadPosition.toLong() and 0xFFFFFFFFL)
            val playedSinceStart = (headFrames - synthHeadOffsetFrames).coerceAtLeast(0L)
            val speed = synthRateAtStart.coerceIn(0.5f, 1.5f).toDouble()
            val hwSec = (synthPlaybackBaseFrame + playedSinceStart * speed) / synthSampleRate.coerceAtLeast(1)
            // Guard against emulators whose AudioTrack head lags at 0 on first frames
            if (playedSinceStart == 0L && synthStartNano > 0L) {
                val wallSec = (System.nanoTime() - synthStartNano) / 1_000_000_000.0
                if (wallSec > 0.25) {
                    val est = (synthPlaybackBaseFrame / synthSampleRate) + (wallSec * speed)
                    return est.coerceIn(0.0, durationSec + 2.0)
                }
            }
            hwSec.coerceIn(0.0, durationSec + 2.0)
        } else {
            val mp = masterPlayer ?: return pausedPositionSec
            val nowNano = System.nanoTime()
            val rawMs = runCatching { mp.currentPosition.toLong() }.getOrDefault(lastAnchorAudioMs)
            val predictedMs = lastAnchorAudioMs + ((nowNano - lastAnchorNano) / 1_000_000L)
            if (rawMs != lastAnchorAudioMs || abs(rawMs - predictedMs) > 45L) {
                lastAnchorAudioMs = rawMs
                lastAnchorNano = nowNano
            }
            if (stemPlayers.size > 1 && nowNano - lastSyncCheckNano > 500_000_000L) {
                lastSyncCheckNano = nowNano
                for ((_, sp) in stemPlayers) {
                    if (sp === mp) continue
                    val pos = runCatching { sp.currentPosition.toLong() }.getOrDefault(rawMs)
                    if (abs(pos - rawMs) > 75L) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            runCatching { sp.seekTo(rawMs, MediaPlayer.SEEK_CLOSEST) }
                        } else {
                            runCatching { sp.seekTo(rawMs.toInt()) }
                        }
                    }
                }
            }
            val smoothedMs = if (nowNano > lastAnchorNano) {
                (lastAnchorAudioMs + ((nowNano - lastAnchorNano) / 1_000_000L))
                    .coerceAtMost(rawMs + 60L)
            } else {
                rawMs
            }
            (smoothedMs / 1000.0).coerceAtLeast(0.0)
        }
    }

    fun getDurationSeconds(): Double = durationSec

    fun isFinished(): Boolean {
        val pos = getPositionSeconds()
        if (pos >= durationSec) return true
        if (!isUsingSynth && !isUsingFallbackClock && isPlaying) {
            val mp = masterPlayer ?: return false
            val stillPlaying = runCatching { mp.isPlaying }.getOrDefault(false)
            if (!stillPlaying && pos > durationSec - 2.0) return true
        }
        return false
    }

    fun release() {
        isPlaying = false
        stopSynthPumpThread()
        runCatching { synthTrack?.stop() }
        runCatching { synthTrack?.flush() }
        runCatching { synthTrack?.release() }
        synthTrack = null
        synthBackingPcm = null
        synthGuitarPcm = null

        stemPlayers.forEach { (_, mp) ->
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.release() }
        }
        stemPlayers.clear()
        masterPlayer = null
    }

    companion object {
        /** Plays a short crisp click tone for interactive audio offset calibration. */
        fun playCalibrationTick(isAccent: Boolean = false) {
            thread(start = true, name = "FretPulseTick") {
                val sr = 22050
                val len = (sr * 0.06).toInt()
                val freq = if (isAccent) 1180.0 else 820.0
                val pcm = ShortArray(len) { i ->
                    val t = i.toDouble() / sr
                    val env = exp(-t * 55.0)
                    (sin(2.0 * PI * freq * t) * env * 22000.0).toInt().toShort()
                }
                val track = runCatching {
                    AudioTrack.Builder()
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_GAME)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                        )
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(sr)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build()
                        )
                        .setBufferSizeInBytes(pcm.size * 2)
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .build()
                }.getOrNull() ?: return@thread
                runCatching {
                    track.write(pcm, 0, pcm.size)
                    track.play()
                    Thread.sleep(90)
                }
                runCatching { track.stop() }
                runCatching { track.release() }
            }
        }
    }
}
