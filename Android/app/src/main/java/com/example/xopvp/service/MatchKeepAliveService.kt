package com.example.xopvp.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import com.example.xopvp.MainActivity
import com.example.xopvp.R
import com.example.xopvp.data.remote.ShamApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONObject

class MatchKeepAliveService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var sessionToken = ""
    private var statusText = "Connecting to an online match..."

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.getStringExtra(EXTRA_SESSION_TOKEN)?.takeIf { it.isNotBlank() }?.let { sessionToken = it }
        intent?.getStringExtra(EXTRA_STATUS_TEXT)?.takeIf { it.isNotBlank() }?.let { statusText = it }

        if (intent?.action == ACTION_LEAVE) {
            val token = sessionToken
            serviceScope.launch {
                try {
                    if (token.isNotBlank()) ShamApi.post("/api/game/leave", JSONObject(), token)
                } catch (error: Exception) {
                    Log.w("ShamPlayMatch", "Could not tell server that app task was closed", error)
                } finally {
                    stopSelf(startId)
                }
            }
            return START_NOT_STICKY
        }

        createNotificationChannel()
        val notification = buildOngoingNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(FOREGROUND_NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(FOREGROUND_NOTIFICATION_ID, notification)
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        leaveAndStop()
        super.onTaskRemoved(rootIntent)
    }

    private fun leaveAndStop() {
        val token = sessionToken
        if (token.isBlank()) {
            stopSelf()
            return
        }
        serviceScope.launch {
            try {
                ShamApi.post("/api/game/leave", JSONObject(), token)
            } catch (error: Exception) {
                Log.w("ShamPlayMatch", "Could not notify the server about app closure", error)
            } finally {
                stopSelf()
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Online matches", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Keeps online matchmaking and active games connected."
                    setShowBadge(false)
                },
            )
        }
    }

    private fun buildOngoingNotification(): Notification = buildStatusNotification(this, statusText)

    companion object {
        private const val CHANNEL_ID = "sham_play_online_match"
        private const val FOREGROUND_NOTIFICATION_ID = 7100
        private const val EXTRA_SESSION_TOKEN = "session_token"
        private const val EXTRA_STATUS_TEXT = "status_text"
        private const val ACTION_START = "com.example.xopvp.MATCH_KEEP_ALIVE_START"
        private const val ACTION_LEAVE = "com.example.xopvp.MATCH_KEEP_ALIVE_LEAVE"

        fun start(context: Context, token: String, statusText: String) {
            val intent = Intent(context, MatchKeepAliveService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_SESSION_TOKEN, token)
                putExtra(EXTRA_STATUS_TEXT, statusText)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent)
            else context.startService(intent)
        }

        fun update(context: Context, text: String) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.notify(FOREGROUND_NOTIFICATION_ID, buildStatusNotification(context, text))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, MatchKeepAliveService::class.java))
        }

        fun leaveOnAppClose(context: Context, token: String) {
            val intent = Intent(context, MatchKeepAliveService::class.java).apply {
                action = ACTION_LEAVE
                putExtra(EXTRA_SESSION_TOKEN, token)
            }
            context.startService(intent)
        }

        private fun buildStatusNotification(context: Context, text: String): Notification {
            val channelBuilder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Notification.Builder(context, CHANNEL_ID)
            } else {
                Notification.Builder(context)
            }
            val openApp = PendingIntent.getActivity(
                context,
                7101,
                Intent(context, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP,
                ),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            return channelBuilder
                .setSmallIcon(R.drawable.sham_play_emblem)
                .setContentTitle("Sham Play")
                .setContentText(text)
                .setContentIntent(openApp)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .build()
        }
    }
}

object MatchNotifications {
    private const val CHANNEL_ID = "sham_play_match_events"
    private const val NOTIFICATION_ID = 7102

    fun showGameStarted(context: Context, opponent: String, english: Boolean) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            Log.w("ShamPlayMatch", "Notification permission is not granted")
            return
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    if (english) "Game started" else "بدء المباراة",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = if (english) "Notifies you when an opponent is found." else "يبلغك عند العثور على خصم وبدء المباراة."
                },
            )
        }
        val openApp = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP,
            ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = if (english) "Game started!" else "بدأت المباراة!"
        val message = if (english) {
            if (opponent.isBlank()) "Your opponent has been found." else "Your opponent is $opponent."
        } else {
            if (opponent.isBlank()) "تم العثور على خصمك." else "تم العثور على الخصم: $opponent."
        }
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, CHANNEL_ID)
        } else {
            Notification.Builder(context)
        }
        try {
            manager.notify(
                NOTIFICATION_ID,
                builder.setSmallIcon(R.drawable.sham_play_emblem)
                    .setContentTitle(title)
                    .setContentText(message)
                    .setContentIntent(openApp)
                    .setAutoCancel(true)
                    .setCategory(Notification.CATEGORY_EVENT)
                    .build(),
            )
        } catch (error: SecurityException) {
            Log.w("ShamPlayMatch", "Notification permission denied", error)
        }
    }
}
