package com.example.media

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.media.app.NotificationCompat.MediaStyle
import androidx.media.session.MediaButtonReceiver
import com.example.MainActivity
import com.example.R

class AnomahMediaService : Service() {

    companion object {
        private const val TAG = "AnomahMediaService"
        const val CHANNEL_ID = "media_playback_channel"
        const val NOTIFICATION_ID = 2042
        const val ACTION_PLAY = "com.example.media.ACTION_PLAY"
        const val ACTION_PAUSE = "com.example.media.ACTION_PAUSE"
        const val ACTION_STOP = "com.example.media.ACTION_STOP"
    }

    inner class LocalBinder : Binder() {
        fun getService(): AnomahMediaService = this@AnomahMediaService
    }

    interface MediaControlCallbacks {
        fun onMediaPlay()
        fun onMediaPause()
        fun onMediaStop()
    }

    private val binder = LocalBinder()
    private lateinit var mediaSession: MediaSessionCompat
    private var callbacks: MediaControlCallbacks? = null

    private var currentTitle: String = "Anomah Tor Media"
    private var currentArtist: String = "Tor Protected Tab"
    private var isPlaying: Boolean = false

    override fun onCreate() {
        super.onCreate()
        mediaSession = MediaSessionCompat(this, "AnomahMediaSession").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() {
                    callbacks?.onMediaPlay()
                }

                override fun onPause() {
                    callbacks?.onMediaPause()
                }

                override fun onStop() {
                    callbacks?.onMediaStop()
                    stopMediaSession()
                }
            })
            isActive = true
        }
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        MediaButtonReceiver.handleIntent(mediaSession, intent)
        when (intent?.action) {
            ACTION_PLAY -> callbacks?.onMediaPlay()
            ACTION_PAUSE -> callbacks?.onMediaPause()
            ACTION_STOP -> {
                callbacks?.onMediaStop()
                stopMediaSession()
            }
        }
        return START_NOT_STICKY
    }

    fun setCallbacks(callbacks: MediaControlCallbacks?) {
        this.callbacks = callbacks
    }

    fun updateMediaState(title: String?, artist: String?, playing: Boolean) {
        currentTitle = title?.takeIf { it.isNotBlank() } ?: "Anomah Tor Media"
        currentArtist = artist?.takeIf { it.isNotBlank() } ?: "Encrypted Tor Stream"
        isPlaying = playing

        mediaSession.setMetadata(
            MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, currentTitle)
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, currentArtist)
                .build()
        )

        val stateCode = if (playing) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED
        val actions = PlaybackStateCompat.ACTION_PLAY or
            PlaybackStateCompat.ACTION_PAUSE or
            PlaybackStateCompat.ACTION_PLAY_PAUSE or
            PlaybackStateCompat.ACTION_STOP

        mediaSession.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(actions)
                .setState(stateCode, PlaybackStateCompat.PLAYBACK_POSITION_UNKNOWN, 1.0f)
                .build()
        )

        try {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), fgsType)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to start foreground media notification", e)
        }
    }

    fun stopMediaSession() {
        isPlaying = false
        mediaSession.isActive = false
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val playPauseAction = if (isPlaying) {
            NotificationCompat.Action(
                android.R.drawable.ic_media_pause,
                "Pause",
                PendingIntent.getService(
                    this,
                    1,
                    Intent(this, AnomahMediaService::class.java).apply { action = ACTION_PAUSE },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
        } else {
            NotificationCompat.Action(
                android.R.drawable.ic_media_play,
                "Play",
                PendingIntent.getService(
                    this,
                    2,
                    Intent(this, AnomahMediaService::class.java).apply { action = ACTION_PLAY },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
        }

        val stopAction = NotificationCompat.Action(
            android.R.drawable.ic_menu_close_clear_cancel,
            "Stop",
            PendingIntent.getService(
                this,
                3,
                Intent(this, AnomahMediaService::class.java).apply { action = ACTION_STOP },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tor_notification)
            .setContentTitle(currentTitle)
            .setContentText(currentArtist)
            .setContentIntent(openAppIntent)
            .setOngoing(isPlaying)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(playPauseAction)
            .addAction(stopAction)
            .setStyle(
                MediaStyle()
                    .setMediaSession(mediaSession.sessionToken)
                    .setShowActionsInCompactView(0, 1)
            )
            .build()
    }

    override fun onDestroy() {
        mediaSession.release()
        super.onDestroy()
    }
}
