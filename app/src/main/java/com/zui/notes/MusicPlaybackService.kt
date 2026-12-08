package com.zui.notes

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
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

class MusicPlaybackService : Service() {
    inner class MusicBinder : Binder() {
        fun service(): MusicPlaybackService = this@MusicPlaybackService
    }

    private val binder = MusicBinder()
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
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
                positionMs = runCatching { active.currentPosition.toLong() }.getOrDefault(positionMs)
                publishMediaSessionState()
                handler.postDelayed(this, 500L)
            }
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
        if (active == null) {
            if (queue.isNotEmpty() && currentIndex in queue.indices) startCurrent()
            return
        }
        if (isPreparing) return
        if (isPlaying) {
            runCatching { active.pause() }
            isPlaying = false
            handler.removeCallbacks(ticker)
            refreshNotification()
        } else {
            runCatching { active.start() }.onSuccess {
                isPlaying = true
                handler.removeCallbacks(ticker)
                handler.post(ticker)
                refreshNotification()
            }.onFailure {
                playbackError = "Could not resume playback."
            }
        }
    }

    internal fun seekTo(position: Long) {
        val active = player ?: return
        if (isPreparing) return
        val maximum = runCatching { active.duration.takeIf { it > 0 }?.toLong() }.getOrNull() ?: currentItem?.durationMs ?: 0L
        val target = position.coerceIn(0L, maximum.coerceAtLeast(0L)).toInt()
        runCatching { active.seekTo(target) }.onSuccess { positionMs = target.toLong() }
    }

    internal fun skip(direction: Int) {
        if (queue.isEmpty()) return
        if (direction < 0 && positionMs > 3_000L) {
            runCatching { player?.seekTo(0) }
            positionMs = 0L
            return
        }
        val nextIndex = currentIndex + direction
        if (nextIndex !in queue.indices) return
        currentIndex = nextIndex
        startCurrent()
    }

    fun stopPlayback() {
        handler.removeCallbacks(ticker)
        releasePlayer()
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
        val item = queue.getOrNull(currentIndex) ?: return
        releasePlayer()
        currentItem = item
        isPreparing = true
        isPlaying = false
        positionMs = 0L
        playbackError = ""
        mediaSession?.isActive = true
        startForegroundNow()
        val nextPlayer = MediaPlayer()
        player = nextPlayer
        try {
            nextPlayer.setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
            nextPlayer.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            nextPlayer.setOnPreparedListener { prepared ->
                if (player !== prepared) return@setOnPreparedListener
                isPreparing = false
                runCatching { prepared.start() }.onSuccess {
                    isPlaying = true
                    handler.removeCallbacks(ticker)
                    handler.post(ticker)
                }.onFailure {
                    playbackError = "Could not start this audio."
                }
                refreshNotification()
            }
            nextPlayer.setOnCompletionListener { completed ->
                if (player !== completed) return@setOnCompletionListener
                isPlaying = false
                isPreparing = false
                positionMs = item.durationMs
                if (currentIndex < queue.lastIndex) {
                    currentIndex++
                    startCurrent()
                } else {
                    refreshNotification()
                    handler.removeCallbacks(ticker)
                }
            }
            nextPlayer.setOnErrorListener { failed, _, _ ->
                if (player === failed) {
                    isPlaying = false
                    isPreparing = false
                    playbackError = "Could not play this audio file or preview."
                    refreshNotification()
                }
                true
            }
            if (item.uri.startsWith("https://", ignoreCase = true)) {
                if (item.headers.isEmpty()) nextPlayer.setDataSource(item.uri)
                else nextPlayer.setDataSource(this, Uri.parse(item.uri), item.headers)
            } else {
                nextPlayer.setDataSource(this, Uri.parse(item.uri))
            }
            nextPlayer.prepareAsync()
        } catch (_: Exception) {
            releasePlayer()
            isPreparing = false
            isPlaying = false
            playbackError = "Could not open this audio file or preview."
            refreshNotification()
        }
    }

    private fun releasePlayer() {
        handler.removeCallbacks(ticker)
        runCatching { player?.reset() }
        runCatching { player?.release() }
        player = null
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
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, notification)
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
        releasePlayer()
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
