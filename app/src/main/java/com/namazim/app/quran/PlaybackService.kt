package com.namazim.app.quran

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.namazim.app.R
import com.namazim.app.app
import com.namazim.app.data.Quran
import com.namazim.app.data.VerseRef
import com.namazim.app.ui.MainActivity
import java.io.File

/**
 * Plays the Qur'an with the screen off and from the notification. The app sends only track names
 * ([Track.id]); the addresses and titles are filled in here.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        // What has been heard once is kept, so hearing it again costs no data and works without a connection.
        val source = CacheDataSource.Factory()
            .setCache(cache(this))
            .setUpstreamDataSourceFactory(DefaultHttpDataSource.Factory().setUserAgent("Namazim"))
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        val speech = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
            .build()
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(source))
            // Steps aside for a call or an ezan notification, and stops when headphones are pulled out.
            .setAudioAttributes(speech, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        // The speed chosen last time; the screens change it while it plays.
        player.setPlaybackSpeed(app.quran.value.playSpeed)
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val track = mediaItem?.let { Track.parse(it.mediaId) } ?: return
                app.quran.update { it.copy(last = VerseRef(track.sura, track.verse)) }
                // On a surah's last file the next surah is lined up, so it carries on by itself.
                if (player.currentMediaItemIndex == player.mediaItemCount - 1 && track.sura < 114) {
                    val next = track.sura + 1
                    // Surahs already left behind are dropped, or the list would grow to the whole Qur'an.
                    val start = (0 until player.mediaItemCount)
                        .first { Track.parse(player.getMediaItemAt(it).mediaId)?.sura == track.sura }
                    if (start > 0) player.removeMediaItems(0, start)
                    player.addMediaItems(
                        Recitation.tracks(track.reciter, Quran.sura(this@PlaybackService, next), next).map(::item),
                    )
                }
            }
        })

        val open = Intent(this, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_PAGE, "sure")
            .setData(Uri.parse("namazim://quran"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        session = MediaSession.Builder(this, player)
            .setCallback(object : MediaSession.Callback {
                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>,
                ): ListenableFuture<MutableList<MediaItem>> = Futures.immediateFuture(
                    mediaItems.mapNotNull { Track.parse(it.mediaId)?.let(::item) }.toMutableList(),
                )
            })
            .setSessionActivity(
                PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
            )
            .build()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider(this).apply { setSmallIcon(R.drawable.ic_notification) },
        )
    }

    private fun item(track: Track): MediaItem {
        val index = Quran.index(this)
        val name = "${index.sura(track.sura).name} Sûresi"
        val details = MediaMetadata.Builder()
            // Set, or the file's own English tag shows through.
            .setAlbumTitle("Kur'an-ı Kerim")
            .setTitle(if (track.basmala) "$name · Besmele" else "$name, ${track.verse}. ayet")
            .setArtist(if (track.reciter == TURKISH_READING) "Türkçe meal · Diyanet Vakfı" else track.reciter.name)
            .build()
        return MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(Recitation.url(index, track))
            .setMediaMetadata(details)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /** Swiping the app away ends a paused session; a playing one goes on. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0 || player.playbackState == Player.STATE_ENDED) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    private companion object {
        const val CACHE_BYTES = 300L * 1024 * 1024
        var audio: SimpleCache? = null

        /** One per folder and process, so it outlives the service. */
        @Synchronized
        fun cache(context: Context): SimpleCache = audio ?: SimpleCache(
            File(context.cacheDir, "quran-audio"),
            LeastRecentlyUsedCacheEvictor(CACHE_BYTES),
            StandaloneDatabaseProvider(context.applicationContext),
        ).also { audio = it }
    }
}
