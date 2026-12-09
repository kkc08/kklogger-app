package com.zui.notes

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

internal data class MusicPlaybackItem(
    val id: String,
    val title: String,
    val artist: String,
    val uri: String,
    val durationMs: Long,
    val headers: Map<String, String> = emptyMap(),
)

@UnstableApi
class MusicPlaybackService : Service() {
    inner class MusicBinder : Binder() {
        fun service(): MusicPlaybackService = this@MusicPlaybackService
    }

    private val binder = MusicBinder()
    private val handler = Handler(Looper.getMainLooper())
    private var player: ExoPlayer? = null
    private var mediaSession: MediaSessionCompat? = null
    private var queue: List<MusicPlaybackItem> = emptyList()
    private var currentIndex = -1
    internal val queueCount: Int get() = queue.size
    internal val queuePosition: Int get() = currentIndex + 1

    internal var currentItem by androidx.compose.runtime.mutableStateOf<MusicPlaybackItem?>(null)
        private set
    internal var isPlaying by androidx.compose.runtime.mutableStateOf(false)
        private set
    internal var isPreparing by androidx.compose.runtime.mutableStateOf(false)
        private set
    internal var positionMs by androidx.compose.runtime.mutableLongStateOf(0L)
        private set
    internal var playbackError by androidx.compose.runtime.mutableStateOf("")
        private set

    private val ticker = object : Runnable {
        override fun run() {
            val active = player
            if (active != null && isPlaying) {
                positionMs = active.currentPosition.coerceAtLeast(0L)
                publishMediaSessionState()
                handler.postDelayed(this, 500L)
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            isPreparing = playbackState == Player.STATE_BUFFERING
            if (playbackState == Player.STATE_ENDED) {
                isPlaying = false
                isPreparing = false
                positionMs = currentItem?.durationMs ?: positionMs
            }
            refreshNotification()
        }

        override fun onIsPlayingChanged(playing: Boolean) {
            isPlaying = playing
            if (playing) {
                handler.removeCallbacks(ticker)
                handler.post(ticker)
            } else {
                handler.removeCallbacks(ticker)
            }
            refreshNotification()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val index = player?.currentMediaItemIndex ?: -1
            if (index in queue.indices) {
                currentIndex = index
                currentItem = queue[index]
                positionMs = 0L
            }
            refreshNotification()
        }

        override fun onPlayerError(error: PlaybackException) {
            isPlaying = false
            isPreparing = false
            playbackError = "Could not play this audio or preview (${error.errorCodeName})."
            refreshNotification()
        }
    }

    override fun onCreate() {
        super.onCreate()
        mediaSession = MediaSessionCompat(this, "NotepadMusicPlayback").apply {
            setFlags(MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS or MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS)
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() { if (!isPlaying) togglePlayback() }
                override fun onPause() { if (isPlaying) togglePlayback() }
                override fun onSkipToNext() { skip(1) }
                override fun onSkipToPrevious() { skip(-1) }
                override fun onSeekTo(pos: Long) { seekTo(pos) }
                override fun onStop() { stopPlayback() }
            })
        }
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Music playback", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Playback controls for on-device music"
                    setShowBadge(false)
                },
            )
        }
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> togglePlayback()
            ACTION_NEXT -> skip(1)
            ACTION_PREVIOUS -> skip(-1)
            ACTION_STOP -> stopPlayback()
        }
        return START_NOT_STICKY
    }

    internal fun playQueue(items: List<MusicPlaybackItem>, startAt: Int) {
        if (items.isEmpty() || startAt !in items.indices) return
        queue = items
        currentIndex = startAt
        playbackError = ""
        startCurrent()
    }

    internal fun togglePlayback() {
        val active = player
        if (active == null || active.mediaItemCount == 0) {
            if (queue.isNotEmpty() && currentIndex in queue.indices) startCurrent()
            return
        }
        if (active.playWhenReady) {
            active.pause()
        } else {
            if (active.playbackState == Player.STATE_ENDED) active.seekTo(currentIndex, 0L)
            active.play()
        }
    }

    internal fun seekTo(position: Long) {
        val active = player ?: return
        if (isPreparing) return
        val maximum = active.duration.takeIf { it > 0L } ?: currentItem?.durationMs ?: 0L
        val target = position.coerceIn(0L, maximum.coerceAtLeast(0L))
        active.seekTo(target)
        positionMs = target
    }

    internal fun skip(direction: Int) {
        if (queue.isEmpty()) return
        if (direction < 0 && positionMs > 3_000L) {
            seekTo(0L)
            return
        }
        val nextIndex = currentIndex + direction
        if (nextIndex !in queue.indices) return
        currentIndex = nextIndex
        player?.seekTo(nextIndex, 0L) ?: startCurrent()
    }

    fun stopPlayback() {
        handler.removeCallbacks(ticker)
        player?.removeListener(playerListener)
        player?.release()
        player = null
        queue = emptyList()
        currentIndex = -1
        currentItem = null
        isPlaying = false
        isPreparing = false
        positionMs = 0L
        mediaSession?.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(PlaybackStateCompat.ACTION_PLAY)
                .setState(PlaybackStateCompat.STATE_STOPPED, 0L, 0f)
                .build(),
        )
        mediaSession?.isActive = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startCurrent() {
        if (queue.isEmpty() || currentIndex !in queue.indices) return
        val selected = queue[currentIndex]
        currentItem = selected
        isPreparing = true
        isPlaying = false
        positionMs = 0L
        playbackError = ""
        mediaSession?.isActive = true
        startForegroundNow()

        val active = player ?: ExoPlayer.Builder(this).build().also {
            player = it
            it.addListener(playerListener)
        }
        try {
            val sources = queue.map(::mediaSource)
            active.setMediaSources(sources, currentIndex, 0L)
            active.prepare()
            active.playWhenReady = true
        } catch (e: Exception) {
            isPreparing = false
            isPlaying = false
            playbackError = "Could not open this audio or preview (${e.javaClass.simpleName})."
            refreshNotification()
        }
    }

    private fun mediaSource(item: MusicPlaybackItem): MediaSource {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setConnectTimeoutMs(12_000)
            .setReadTimeoutMs(90_000)
            .setAllowCrossProtocolRedirects(false)
            .setDefaultRequestProperties(item.headers)
        val dataSourceFactory = DefaultDataSource.Factory(this, httpFactory)
        val mediaItem = MediaItem.Builder()
            .setMediaId(item.id)
            .setUri(item.uri)
            .build()
        return ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItem)
    }

    private fun startForegroundNow() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun refreshNotification() {
        publishMediaSessionState()
        val notification = buildNotification()
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
    }

    private fun publishMediaSessionState() {
        val session = mediaSession ?: return
        val item = currentItem
        if (item != null) {
            session.setMetadata(
                MediaMetadataCompat.Builder()
                    .putString(MediaMetadataCompat.METADATA_KEY_TITLE, item.title)
                    .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, item.artist)
                    .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, item.durationMs)
                    .build(),
            )
        } else {
            session.setMetadata(null)
        }
        val actions = PlaybackStateCompat.ACTION_PLAY or
            PlaybackStateCompat.ACTION_PAUSE or
            PlaybackStateCompat.ACTION_PLAY_PAUSE or
            PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
            PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
            PlaybackStateCompat.ACTION_SEEK_TO or
            PlaybackStateCompat.ACTION_STOP
        val state = when {
            isPreparing -> PlaybackStateCompat.STATE_BUFFERING
            isPlaying -> PlaybackStateCompat.STATE_PLAYING
            item != null -> PlaybackStateCompat.STATE_PAUSED
            else -> PlaybackStateCompat.STATE_STOPPED
        }
        session.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(actions)
                .setState(state, positionMs, if (isPlaying) 1f else 0f)
                .build(),
        )
    }

    private fun buildNotification() = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_media_play)
        .setContentTitle(currentItem?.title ?: "Music")
        .setContentText(currentItem?.artist?.ifBlank { "On-device playback" } ?: "On-device playback")
        .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setOnlyAlertOnce(true)
        .setOngoing(currentItem != null)
        .setContentIntent(
            PendingIntent.getActivity(
                this,
                40,
                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("openMusic", true),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ),
        )
        .addAction(android.R.drawable.ic_media_previous, "Previous", serviceAction(ACTION_PREVIOUS, 41))
        .addAction(
            if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
            if (isPlaying) "Pause" else "Play",
            serviceAction(ACTION_TOGGLE, 42),
        )
        .addAction(android.R.drawable.ic_media_next, "Next", serviceAction(ACTION_NEXT, 43))
        .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", serviceAction(ACTION_STOP, 44))
        .setStyle(
            androidx.media.app.NotificationCompat.MediaStyle()
                .setMediaSession(mediaSession?.sessionToken)
                .setShowActionsInCompactView(0, 1, 2),
        )
        .build()

    private fun serviceAction(action: String, requestCode: Int) = PendingIntent.getService(
        this,
        requestCode,
        Intent(this, MusicPlaybackService::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        player?.removeListener(playerListener)
        player?.release()
        player = null
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "music_playback"
        private const val NOTIFICATION_ID = 7342
        const val ACTION_TOGGLE = "com.zui.notes.music.TOGGLE"
        const val ACTION_NEXT = "com.zui.notes.music.NEXT"
        const val ACTION_PREVIOUS = "com.zui.notes.music.PREVIOUS"
        const val ACTION_STOP = "com.zui.notes.music.STOP"
    }
}
