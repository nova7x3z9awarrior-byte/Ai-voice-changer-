package com.example.data

import android.media.MediaPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class PlaybackState(
    val playingId: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Int = 0,
    val durationMs: Int = 0
)

class AudioPlayerManager {
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main)

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    fun togglePlay(item: RecordingItem) {
        val current = _state.value
        if (current.playingId == item.id && current.isPlaying) {
            pause()
            return
        }
        if (current.playingId == item.id && !current.isPlaying && mediaPlayer != null) {
            mediaPlayer?.start()
            _state.value = current.copy(isPlaying = true)
            startProgressTicker()
            return
        }
        playNew(item)
    }

    private fun playNew(item: RecordingItem) {
        stop()
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(item.filePath)
                prepare()
                setOnCompletionListener {
                    stop()
                }
                start()
            }
            mediaPlayer = mp
            _state.value = PlaybackState(
                playingId = item.id,
                isPlaying = true,
                positionMs = 0,
                durationMs = mp.duration.coerceAtLeast(1)
            )
            startProgressTicker()
        }.onFailure {
            stop()
        }
    }

    fun pause() {
        runCatching { mediaPlayer?.pause() }
        progressJob?.cancel()
        _state.value = _state.value.copy(isPlaying = false)
    }

    fun seekTo(positionMs: Int) {
        runCatching {
            mediaPlayer?.seekTo(positionMs)
            _state.value = _state.value.copy(positionMs = positionMs)
        }
    }

    fun stop() {
        progressJob?.cancel()
        progressJob = null
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        _state.value = PlaybackState()
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (mediaPlayer != null && _state.value.isPlaying) {
                val pos = runCatching { mediaPlayer?.currentPosition ?: 0 }.getOrDefault(0)
                val dur = runCatching { mediaPlayer?.duration ?: _state.value.durationMs }.getOrDefault(1)
                _state.value = _state.value.copy(
                    positionMs = pos,
                    durationMs = dur.coerceAtLeast(1)
                )
                delay(80L)
            }
        }
    }
}
