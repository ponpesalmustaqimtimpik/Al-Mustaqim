package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.MediaStyleNotificationHelper
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * State pemutaran audio dan pelacakan durasi mode Istima' Haidh (Target mutlak 45 menit).
 */
data class IstimaHaidhAudioState(
    val isIstimaHaidhActive: Boolean = false,
    val isPlaying: Boolean = false,
    val elapsedMs: Long = 0L,
    val targetMs: Long = AudioPlayerService.ISTIMA_HAIDH_TARGET_DURATION_MS,
    val isCompleted: Boolean = false,
    val currentTitle: String = "Murottal Al-Qur'an",
    val formattedRemaining: String = "45:00"
)

/**
 * Modern Background Audio Service menggunakan Jetpack Media3 ExoPlayer & MediaSession.
 * - Mematuhi batasan foreground service Android 14+ (API 34/35/36) dengan FOREGROUND_SERVICE_MEDIA_PLAYBACK.
 * - Anti-terhenti di background dengan WakeLock & audio focus handling terintegrasi.
 * - Timer durasi akurat untuk memenuhi target mutlak 45 menit mode Istima' Haidh bagi santriwati.
 */
class AudioPlayerService : MediaSessionService() {

    private var exoPlayer: ExoPlayer? = null
    private var mediaSession: MediaSession? = null

    // Handler untuk polling durasi akurat Istima' Haidh
    private val mainHandler = Handler(Looper.getMainLooper())
    private var istimaStartTimeRealtime: Long = 0L
    private var istimaAccumulatedMs: Long = 0L
    private var isIstimaMode: Boolean = false
    private var currentSurahTitle: String = "Murottal Istima' Al-Mustaqim"

    private val tickerRunnable = object : Runnable {
        override fun run() {
            if (isIstimaMode && exoPlayer?.isPlaying == true) {
                val currentChunk = SystemClock.elapsedRealtime() - istimaStartTimeRealtime
                val totalElapsed = istimaAccumulatedMs + currentChunk
                val remainingMs = (ISTIMA_HAIDH_TARGET_DURATION_MS - totalElapsed).coerceAtLeast(0L)

                val seconds = (remainingMs / 1000) % 60
                val minutes = (remainingMs / (1000 * 60))
                val formatted = "%02d:%02d".format(minutes, seconds)

                if (totalElapsed >= ISTIMA_HAIDH_TARGET_DURATION_MS) {
                    // Target 45 Menit Tercapai Secara Akurat
                    exoPlayer?.pause()
                    _istimaAudioState.value = _istimaAudioState.value.copy(
                        elapsedMs = ISTIMA_HAIDH_TARGET_DURATION_MS,
                        isCompleted = true,
                        isPlaying = false,
                        formattedRemaining = "00:00 (Selesai)"
                    )
                    updateNotification(isCompleted = true)
                    Log.i(TAG, "Target mutlak 45 menit mode Istima' Haidh tercapai!")
                    return
                } else {
                    _istimaAudioState.value = _istimaAudioState.value.copy(
                        elapsedMs = totalElapsed,
                        isPlaying = true,
                        formattedRemaining = formatted
                    )
                    updateNotification(isCompleted = false)
                    mainHandler.postDelayed(this, 1000L)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        // 1. Inisialisasi ExoPlayer dengan atribut ucapan/murottal & wake lock
        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
            .setUsage(C.USAGE_MEDIA)
            .build()

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setHandleAudioBecomingNoisy(true)
            .build()

        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    if (isIstimaMode) {
                        istimaStartTimeRealtime = SystemClock.elapsedRealtime()
                        mainHandler.removeCallbacks(tickerRunnable)
                        mainHandler.post(tickerRunnable)
                    }
                } else {
                    if (isIstimaMode) {
                        val currentChunk = SystemClock.elapsedRealtime() - istimaStartTimeRealtime
                        istimaAccumulatedMs += currentChunk.coerceAtLeast(0L)
                        mainHandler.removeCallbacks(tickerRunnable)
                    }
                }

                _istimaAudioState.value = _istimaAudioState.value.copy(
                    isPlaying = isPlaying
                )
                updateNotification(isCompleted = _istimaAudioState.value.isCompleted)
            }
        })

        exoPlayer = player

        // 2. Inisialisasi MediaSession resmi
        mediaSession = MediaSession.Builder(this, player).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: return super.onStartCommand(intent, flags, startId)
        when (action) {
            ACTION_START_ISTIMA_HAIDH -> {
                val audioUri = intent.getStringExtra(EXTRA_AUDIO_URI)
                val title = intent.getStringExtra(EXTRA_SURAH_TITLE) ?: "Istima' Haidh 45 Menit"
                startIstimaHaidhSession(audioUri, title)
            }
            ACTION_PLAY -> {
                exoPlayer?.play()
            }
            ACTION_PAUSE -> {
                exoPlayer?.pause()
            }
            ACTION_STOP_SERVICE -> {
                stopForegroundPlayback()
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun startIstimaHaidhSession(audioUri: String?, title: String) {
        isIstimaMode = true
        currentSurahTitle = title
        istimaAccumulatedMs = 0L
        istimaStartTimeRealtime = SystemClock.elapsedRealtime()

        _istimaAudioState.value = IstimaHaidhAudioState(
            isIstimaHaidhActive = true,
            isPlaying = true,
            elapsedMs = 0L,
            targetMs = ISTIMA_HAIDH_TARGET_DURATION_MS,
            isCompleted = false,
            currentTitle = title,
            formattedRemaining = "45:00"
        )

        // Promosi ke Foreground Service resmi Android 14+
        val notification = buildPlaybackNotification(isCompleted = false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        exoPlayer?.let { player ->
            if (!audioUri.isNullOrBlank()) {
                val metadata = MediaMetadata.Builder()
                    .setTitle("Mode Istima' Haidh: $title")
                    .setArtist("MTsT Al-Mustaqim")
                    .build()
                val mediaItem = MediaItem.Builder()
                    .setUri(audioUri)
                    .setMediaMetadata(metadata)
                    .build()
                player.setMediaItem(mediaItem)
                player.prepare()
            }
            player.play()
        }

        mainHandler.removeCallbacks(tickerRunnable)
        mainHandler.post(tickerRunnable)
    }

    private fun updateNotification(isCompleted: Boolean) {
        runCatching {
            val notification = buildPlaybackNotification(isCompleted)
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.notify(NOTIFICATION_ID, notification)
        }.onFailure { e ->
            Log.w(TAG, "Unable to post playback notification: ${e.message}")
        }
    }

    @OptIn(UnstableApi::class)
    private fun buildPlaybackNotification(isCompleted: Boolean): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pausePlayIntent = Intent(this, AudioPlayerService::class.java).apply {
            action = if (exoPlayer?.isPlaying == true) ACTION_PAUSE else ACTION_PLAY
        }
        val pausePlayPendingIntent = PendingIntent.getService(
            this,
            1,
            pausePlayIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, AudioPlayerService::class.java).apply {
            action = ACTION_STOP_SERVICE
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            2,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val statusText = if (isCompleted) {
            "Target 45 Menit Selesai Alhamdulillah"
        } else {
            "Sisa Waktu: ${_istimaAudioState.value.formattedRemaining} | MTsT Al-Mustaqim"
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_audio)
            .setContentTitle("Mode Istima' Haidh: $currentSurahTitle")
            .setContentText(statusText)
            .setContentIntent(contentPendingIntent)
            .setOngoing(!isCompleted && (exoPlayer?.isPlaying == true))
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        mediaSession?.let { session ->
            builder.setStyle(MediaStyleNotificationHelper.MediaStyle(session))
        }

        if (!isCompleted) {
            val playPauseActionIcon = if (exoPlayer?.isPlaying == true) {
                android.R.drawable.ic_media_pause
            } else {
                android.R.drawable.ic_media_play
            }
            val playPauseActionTitle = if (exoPlayer?.isPlaying == true) "Jeda" else "Putar"

            builder.addAction(playPauseActionIcon, playPauseActionTitle, pausePlayPendingIntent)
            builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, "Hentikan", stopPendingIntent)
        }

        return builder.build()
    }

    private fun stopForegroundPlayback() {
        mainHandler.removeCallbacks(tickerRunnable)
        exoPlayer?.stop()
        _istimaAudioState.value = _istimaAudioState.value.copy(isPlaying = false)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Pemutar Audio Tahfidz Al-Mustaqim",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Notifikasi pemutaran latar belakang murottal dan target 45 menit Istima' Haidh"
                setShowBadge(false)
            }
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(tickerRunnable)
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        exoPlayer = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "AudioPlayerService"
        private const val CHANNEL_ID = "tahfidz_audio_playback_channel"
        private const val NOTIFICATION_ID = 4501

        const val ISTIMA_HAIDH_TARGET_DURATION_MS = 45L * 60L * 1000L // 45 Menit Mutlak (2.700.000 ms)

        const val ACTION_START_ISTIMA_HAIDH = "com.example.service.action.START_ISTIMA_HAIDH"
        const val ACTION_PLAY = "com.example.service.action.PLAY"
        const val ACTION_PAUSE = "com.example.service.action.PAUSE"
        const val ACTION_STOP_SERVICE = "com.example.service.action.STOP"

        const val EXTRA_AUDIO_URI = "extra_audio_uri"
        const val EXTRA_SURAH_TITLE = "extra_surah_title"

        private val _istimaAudioState = MutableStateFlow(IstimaHaidhAudioState())
        val istimaAudioState: StateFlow<IstimaHaidhAudioState> = _istimaAudioState.asStateFlow()

        fun startIstimaHaidh(context: Context, audioUri: String? = null, surahTitle: String = "Juz 30 Murottal") {
            val intent = Intent(context, AudioPlayerService::class.java).apply {
                action = ACTION_START_ISTIMA_HAIDH
                putExtra(EXTRA_AUDIO_URI, audioUri)
                putExtra(EXTRA_SURAH_TITLE, surahTitle)
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }.onFailure { e ->
                Log.w(TAG, "Unable to start AudioPlayerService: ${e.message}")
            }
        }

        fun pausePlayback(context: Context) {
            runCatching {
                val intent = Intent(context, AudioPlayerService::class.java).apply { action = ACTION_PAUSE }
                context.startService(intent)
            }
        }

        fun resumePlayback(context: Context) {
            runCatching {
                val intent = Intent(context, AudioPlayerService::class.java).apply { action = ACTION_PLAY }
                context.startService(intent)
            }
        }

        fun stopPlayback(context: Context) {
            runCatching {
                val intent = Intent(context, AudioPlayerService::class.java).apply { action = ACTION_STOP_SERVICE }
                context.startService(intent)
            }
        }
    }
}
