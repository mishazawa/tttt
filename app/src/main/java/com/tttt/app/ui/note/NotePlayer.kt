package com.tttt.app.ui.note

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.IOException

/**
 * What the player shows.
 *
 * @property isReady the recording is loaded and can be played; false if it can't be.
 */
data class PlayerState(
    val isReady: Boolean = false,
    val isPlaying: Boolean = false,
    val positionMillis: Long = 0,
    val durationMillis: Long = 0,
)

/**
 * Plays one recording with the platform's [MediaPlayer]. Use it from the main thread, and
 * [release] it when the screen goes away; [rememberNotePlayer] does both.
 */
class NotePlayer(audioPath: String) {
    private val player = MediaPlayer()
    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    /** The player is prepared and not released or broken: only then may it be controlled. */
    private val isUsable get() = _state.value.isReady

    init {
        player.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        player.setOnPreparedListener { prepared ->
            _state.value = PlayerState(isReady = true, durationMillis = prepared.duration.toLong())
        }
        player.setOnCompletionListener {
            // Back to the start, ready to play again.
            player.seekTo(0)
            _state.update { it.copy(isPlaying = false, positionMillis = 0) }
        }
        player.setOnErrorListener { _, what, extra ->
            Log.w(TAG, "Playback failed: $what, $extra")
            _state.value = PlayerState()
            true
        }
        try {
            player.setDataSource(audioPath)
            player.prepareAsync()
        } catch (e: IOException) {
            // E.g. the m4a is still being made after a crash. The player stays disabled.
            Log.w(TAG, "Can't open $audioPath", e)
        }
    }

    fun togglePlayback() {
        if (!isUsable) return
        if (player.isPlaying) {
            pause()
        } else {
            player.start()
            _state.update { it.copy(isPlaying = true) }
        }
    }

    fun pause() {
        if (!isUsable || !player.isPlaying) return
        player.pause()
        _state.update { it.copy(isPlaying = false, positionMillis = player.currentPosition.toLong()) }
    }

    fun seekTo(positionMillis: Long) {
        if (!isUsable) return
        player.seekTo(positionMillis, MediaPlayer.SEEK_CLOSEST)
        _state.update { it.copy(positionMillis = positionMillis) }
    }

    /** Keeps [state]'s position up to date while playing. Runs until cancelled. */
    suspend fun followPosition() {
        while (true) {
            if (isUsable && player.isPlaying) {
                _state.update { it.copy(positionMillis = player.currentPosition.toLong()) }
            }
            delay(POSITION_UPDATE_MILLIS)
        }
    }

    fun release() {
        _state.value = PlayerState()
        player.release()
    }

    private companion object {
        const val TAG = "NotePlayer"
        const val POSITION_UPDATE_MILLIS = 100L
    }
}

/**
 * A [NotePlayer] for [audioPath] that lives as long as the caller is shown: it pauses when the
 * app goes to the background and is released when the screen closes.
 */
@Composable
fun rememberNotePlayer(audioPath: String): NotePlayer {
    val player = remember(audioPath) { NotePlayer(audioPath) }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { player.pause() }
    LaunchedEffect(player) { player.followPosition() }
    return player
}
