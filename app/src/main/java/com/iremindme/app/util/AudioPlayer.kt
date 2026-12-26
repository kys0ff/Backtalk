package com.iremindme.app.util

import android.content.Context
import android.media.MediaPlayer
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Utility class for playing audio files.
 */
class AudioPlayer(private val context: Context? = null) {

    private var player: MediaPlayer? = null
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var progressJob: Job? = null
    
    private val _isPlaying = MutableStateFlow(false)
    val isPlaying = _isPlaying.asStateFlow()

    private val _progress = MutableStateFlow(0f)
    val progress = _progress.asStateFlow()

    private val _currentPath = MutableStateFlow<String?>(null)
    val currentPath = _currentPath.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed = _playbackSpeed.asStateFlow()

    fun playFile(file: File, onCompletion: () -> Unit = {}) {
        stop()
        val mediaPlayer = MediaPlayer()
        try {
            val appContext = context
            if (appContext == null) {
                mediaPlayer.setDataSource(file.absolutePath)
            } else {
                mediaPlayer.setDataSource(appContext, AttachmentContentUris.forFile(appContext, file))
            }
            mediaPlayer.prepare()
        } catch (e: Exception) {
            // A truncated or unreadable voice note must not crash the tap handler, and the
            // instance has to be released here because it is never assigned to [player].
            mediaPlayer.release()
            return
        }
        player = mediaPlayer
        _currentPath.value = file.absolutePath
        mediaPlayer.setOnCompletionListener {
            _isPlaying.value = false
            _progress.value = 1f
            stopProgressUpdate()
            onCompletion()
        }
        mediaPlayer.start()
        applyPlaybackSpeed(_playbackSpeed.value)
        _isPlaying.value = true
        startProgressUpdate()
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.5f)
        _playbackSpeed.value = clamped
        applyPlaybackSpeed(clamped)
    }

    fun cyclePlaybackSpeed(): Float {
        val next = when {
            _playbackSpeed.value < 1.25f -> 1.5f
            _playbackSpeed.value < 1.75f -> 2.0f
            else -> 1.0f
        }
        setPlaybackSpeed(next)
        return next
    }

    fun seekToFraction(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        player?.let { mp ->
            if (mp.duration > 0) {
                runCatching { mp.seekTo((mp.duration * clamped).toInt()) }
                _progress.value = clamped
            }
        }
    }

    private fun applyPlaybackSpeed(speed: Float) {
        player?.let { mp ->
            runCatching {
                mp.playbackParams = mp.playbackParams.setSpeed(speed)
            }
        }
    }

    private fun startProgressUpdate() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (true) {
                player?.let {
                    if (it.isPlaying && it.duration > 0) {
                        _progress.value = it.currentPosition.toFloat() / it.duration
                    }
                }
                delay(16) // ~60fps for smooth progress
            }
        }
    }

    private fun stopProgressUpdate() {
        progressJob?.cancel()
        progressJob = null
    }

    fun stop() {
        stopProgressUpdate()
        val mp = player
        player = null
        if (mp != null) {
            runCatching { mp.stop() }
            runCatching { mp.release() }
        }
        _isPlaying.value = false
        _progress.value = 0f
        _currentPath.value = null
    }

    fun pause() {
        runCatching { player?.pause() }
        _isPlaying.value = false
        stopProgressUpdate()
    }

    fun resume() {
        player?.let { mp ->
            runCatching {
                mp.start()
                applyPlaybackSpeed(_playbackSpeed.value)
                _isPlaying.value = true
                startProgressUpdate()
            }
        }
    }
}
