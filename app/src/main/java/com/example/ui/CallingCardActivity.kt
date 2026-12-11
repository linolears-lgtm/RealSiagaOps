package com.example.ui

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.example.data.AlertPriority
import com.example.data.CallingCardAlert
import com.example.data.SiagaOpsRepository
import com.example.engine.CallingCardNotifier
import com.example.ui.theme.SiagaOpsTheme
import kotlinx.coroutines.launch

/**
 * Lock-screen-capable Activity launched via High-Priority FullScreenIntent notification
 * when a Calling Card alert arrives while the device is locked or the app is in background.
 */
class CallingCardActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableLockScreenDisplay()
        enableEdgeToEdge()

        val alertId = intent.getStringExtra(CallingCardNotifier.EXTRA_ALERT_ID).orEmpty()
        val teamId = intent.getStringExtra(CallingCardNotifier.EXTRA_TEAM_ID).orEmpty()
        val title = intent.getStringExtra(CallingCardNotifier.EXTRA_TITLE).orEmpty()
            .ifBlank { "Peringatan Pusat Komando" }
        val body = intent.getStringExtra(CallingCardNotifier.EXTRA_BODY).orEmpty()
            .ifBlank { "Harap segera konfirmasi penerimaan instruksi ini." }
        val sender = intent.getStringExtra(CallingCardNotifier.EXTRA_SENDER).orEmpty()
            .ifBlank { "Pusat Komando" }
        val priority = AlertPriority.fromRaw(intent.getStringExtra(CallingCardNotifier.EXTRA_PRIORITY))

        setContent {
            SiagaOpsTheme {
                CallingCardFullScreenContent(
                    title = title,
                    body = body,
                    senderName = sender,
                    priority = priority,
                    timestampMs = System.currentTimeMillis(),
                    onAcknowledge = {
                        CallingCardNotifier.stopAlertSoundAndVibration(this@CallingCardActivity)
                        if (alertId.isNotBlank() && teamId.isNotBlank()) {
                            val repo = SiagaOpsRepository(this@CallingCardActivity)
                            lifecycleScope.launch {
                                repo.acknowledgeAlert(
                                    teamId = teamId,
                                    alert = CallingCardAlert(
                                        id = alertId,
                                        teamId = teamId,
                                        title = title,
                                        body = body,
                                        targetUid = "ALL"
                                    )
                                )
                                finish()
                            }
                        } else {
                            finish()
                        }
                    }
                )
            }
        }
    }

    private fun enableLockScreenDisplay() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            km.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }
    }
}
