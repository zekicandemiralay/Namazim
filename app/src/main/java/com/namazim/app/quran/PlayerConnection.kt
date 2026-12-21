package com.namazim.app.quran

import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.namazim.app.data.Quran
import com.namazim.app.data.SuraText

/** What the playback service is doing, as the screens need it. */
data class Playing(
    /** Null while nothing has been chosen. */
    val track: Track? = null,
    /** Playing, or about to once enough has arrived. */
    val active: Boolean = false,
    val loading: Boolean = false,
    /** The audio could not be fetched. */
    val failed: Boolean = false,
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
)

private fun playing(player: Player): Playing {
    val failed = player.playerError != null
    val active = player.playWhenReady && !failed &&
        player.playbackState != Player.STATE_ENDED && player.playbackState != Player.STATE_IDLE
    return Playing(
        track = player.currentMediaItem?.let { Track.parse(it.mediaId) },
        active = active,
        loading = active && player.playbackState == Player.STATE_BUFFERING,
        failed = failed,
        hasPrevious = player.hasPreviousMediaItem(),
        hasNext = player.hasNextMediaItem(),
    )
}

/** The screen's hold on the playback service; the controller is null for the first instant. */
class PlayerConnection(val controller: MediaController?, val state: Playing)

@Composable
fun rememberPlayer(): PlayerConnection {
    val context = LocalContext.current
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var state by remember { mutableStateOf(Playing()) }
    DisposableEffect(context) {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val connecting = MediaController.Builder(context, token).buildAsync()
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                state = playing(player)
            }
        }
        connecting.addListener({
            if (!connecting.isCancelled) {
                runCatching { connecting.get() }.onSuccess {
                    it.addListener(listener)
                    controller = it
                    state = playing(it)
                }
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            controller?.removeListener(listener)
            controller = null
            MediaController.releaseFuture(connecting)
        }
    }
    return PlayerConnection(controller, state)
}

/** Lines up a surah and starts at [verse]; with [start] false it only gets there. */
fun MediaController.listen(reciter: Reciter, text: SuraText, sura: Int, verse: Int, start: Boolean = true) {
    val tracks = Recitation.tracks(reciter, text, sura)
    setMediaItems(
        tracks.map { MediaItem.Builder().setMediaId(it.id).build() },
        Recitation.startIndex(tracks, verse),
        0L,
    )
    prepare()
    if (start) play() else pause()
}

/** Stores a choice about the voice and, when something is lined up, carries on from the same verse in it. */
fun QuranPrefs.choose(context: Context, player: MediaController?, change: (QuranChoices) -> QuranChoices) {
    update(change)
    player?.takeIf { it.isCommandAvailable(Player.COMMAND_SET_SPEED_AND_PITCH) }?.setPlaybackSpeed(value.playSpeed)
    val track = player?.currentMediaItem?.let { Track.parse(it.mediaId) } ?: return
    val reciter = value.reciter
    if (reciter != track.reciter) {
        player.listen(reciter, Quran.sura(context, track.sura), track.sura, track.verse, playing(player).active)
    }
}

/** The one button: pause, go on, try again after a failure, or start over at the end. */
fun MediaController.toggle() {
    when {
        playerError != null -> {
            prepare()
            play()
        }
        playbackState == Player.STATE_ENDED -> {
            // From the top of the surah that just ended; the one before it may still be lined up too.
            val sura = currentMediaItem?.let { Track.parse(it.mediaId)?.sura }
            val first = (0 until mediaItemCount).firstOrNull { Track.parse(getMediaItemAt(it).mediaId)?.sura == sura }
            seekTo(first ?: 0, 0L)
            play()
        }
        playWhenReady -> pause()
        else -> play()
    }
}
