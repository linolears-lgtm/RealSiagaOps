package com.example.engine

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

/**
 * Foreground Service (foregroundServiceType="location") keeping active duty telemetry transparent
 * and reliable on Android 14+ when personnel enable On-Duty mode.
 */
class DutyTelemetryService : Service() {

    companion object {
        private const val ACTION_START = "com.example.action.START_DUTY"
        private const val ACTION_STOP = "com.example.action.STOP_DUTY"
        private const val EXTRA_TEAM_NAME = "extra_team_name"

        fun start(context: Context, teamName: String) {
            val intent = Intent(context, DutyTelemetryService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TEAM_NAME, teamName)
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, DutyTelemetryService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.stopService(intent)
            } catch (_: Exception) {
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        CallingCardNotifier.ensureChannels(this)
        val teamName = intent?.getStringExtra(EXTRA_TEAM_NAME).orEmpty().ifBlank { "SiagaOps" }
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                this.flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CallingCardNotifier.CHANNEL_DUTY)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("SiagaOps • Siaga Tugas Aktif")
            .setContentText("Memantau GPS, sensor gerak, & jalur komando ($teamName)")
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                CallingCardNotifier.NOTIFICATION_ID_DUTY,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(CallingCardNotifier.NOTIFICATION_ID_DUTY, notification)
        }

        return START_STICKY
    }
}
