package com.example.engine

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.AlertPriority
import com.example.data.CallingCardAlert
import com.example.ui.CallingCardActivity

/**
 * Play-Policy-compliant Calling Card alert dispatcher.
 * Uses Android's official High-Priority Full-Screen Intent notification channel
 * + tactile vibration & alert tone to interrupt locked/background screens without SYSTEM_ALERT_WINDOW.
 */
object CallingCardNotifier {

    const val CHANNEL_CALLING_CARD = "siagaops_calling_card_v1"
    const val CHANNEL_DUTY = "siagaops_duty_service_v1"
    const val NOTIFICATION_ID_ALERT = 4101
    const val NOTIFICATION_ID_DUTY = 4102

    const val EXTRA_ALERT_ID = "extra_alert_id"
    const val EXTRA_TEAM_ID = "extra_team_id"
    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_BODY = "extra_body"
    const val EXTRA_SENDER = "extra_sender"
    const val EXTRA_PRIORITY = "extra_priority"

    private var activeRingtone: Ringtone? = null

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)

        val alertChannel = NotificationChannel(
            CHANNEL_CALLING_CARD,
            context.getString(R.string.notif_channel_calling_card),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notif_channel_calling_card_desc)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 450, 200, 450, 200, 600)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            setBypassDnd(true)
            setSound(
                soundUri,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
        }
        nm.createNotificationChannel(alertChannel)

        val dutyChannel = NotificationChannel(
            CHANNEL_DUTY,
            context.getString(R.string.notif_channel_duty),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.notif_channel_duty_desc)
        }
        nm.createNotificationChannel(dutyChannel)
    }

    fun triggerAlertSoundAndVibration(context: Context, urgent: Boolean) {
        stopAlertSoundAndVibration(context)
        try {
            val uri = if (urgent) {
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            } else {
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            }
            activeRingtone = RingtoneManager.getRingtone(context, uri)?.apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    isLooping = urgent
                }
                play()
            }
        } catch (_: Exception) {
        }

        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            val pattern = if (urgent) {
                longArrayOf(0, 500, 200, 500, 200, 700)
            } else {
                longArrayOf(0, 300, 150, 300)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, if (urgent) 0 else -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, if (urgent) 0 else -1)
            }
        } catch (_: Exception) {
        }
    }

    fun stopAlertSoundAndVibration(context: Context) {
        try {
            activeRingtone?.stop()
            activeRingtone = null
        } catch (_: Exception) {
        }
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            vibrator.cancel()
        } catch (_: Exception) {
        }
        try {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID_ALERT)
        } catch (_: Exception) {
        }
    }

    fun postFullScreenCallingCardNotification(context: Context, alert: CallingCardAlert) {
        ensureChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val fullScreenIntent = Intent(context, CallingCardActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_ALERT_ID, alert.id)
            putExtra(EXTRA_TEAM_ID, alert.teamId)
            putExtra(EXTRA_TITLE, alert.title)
            putExtra(EXTRA_BODY, alert.body)
            putExtra(EXTRA_SENDER, alert.senderName)
            putExtra(EXTRA_PRIORITY, alert.priority)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_ALERT,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val isUrgent = AlertPriority.fromRaw(alert.priority) == AlertPriority.URGENT
        val notification = NotificationCompat.Builder(context, CHANNEL_CALLING_CARD)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(if (isUrgent) "DARURAT: ${alert.title}" else "INSTRUKSI: ${alert.title}")
            .setContentText("${alert.senderName}: ${alert.body}")
            .setStyle(NotificationCompat.BigTextStyle().bigText(alert.body))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(if (isUrgent) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setFullScreenIntent(pendingIntent, true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_ALERT, notification)
        } catch (_: SecurityException) {
        }
    }
}
