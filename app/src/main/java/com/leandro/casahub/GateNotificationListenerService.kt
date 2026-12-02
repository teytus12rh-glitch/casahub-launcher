package com.leandro.casahub

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.speech.tts.TextToSpeech
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class GateNotificationListenerService : NotificationListenerService(), TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var lastSpokenTime = 0L
    private var lastState = ""

    companion object {
        const val ACTION_GATE_UPDATE = "com.leandro.casahub.GATE_UPDATE"
        const val EXTRA_STATE = "gate_state"
        const val EXTRA_TIME = "gate_time"
        const val EXTRA_TEXT = "gate_text"
        const val PREFS_NAME = "casahub_prefs"
        const val KEY_EWELINK_ONLY = "ewelink_only"
        const val KEY_VOICE_ENABLED = "voice_enabled"
        const val EWELINK_PACKAGE = "com.coolkit"
    }

    override fun onCreate() {
        super.onCreate()
        tts = TextToSpeech(this, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("pt", "BR")
            ttsReady = true
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val ewelinkOnly = prefs.getBoolean(KEY_EWELINK_ONLY, true)
        if (ewelinkOnly && sbn.packageName != EWELINK_PACKAGE) return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val combined = "$title $text".lowercase(Locale("pt", "BR"))

        val isGateOrSensor = combined.contains("portão") ||
            combined.contains("portao") ||
            combined.contains("sensor") ||
            combined.contains("garagem") ||
            sbn.packageName == EWELINK_PACKAGE

        if (!isGateOrSensor) return

        val detectedState = when {
            combined.contains("aberto") || combined.contains("abriu") || combined.contains("open") -> "ABERTO"
            combined.contains("fechado") || combined.contains("fechou") || combined.contains("close") -> "FECHADO"
            else -> return
        }

        val now = System.currentTimeMillis()
        if (detectedState == lastState && (now - lastSpokenTime) < 3000L) return
        lastState = detectedState
        lastSpokenTime = now

        val timeFormatted = SimpleDateFormat("HH:mm:ss", Locale("pt", "BR")).format(Date(now))
        val speechMessage = if (detectedState == "ABERTO") {
            "Atenção, o portão foi aberto."
        } else {
            "O portão foi fechado."
        }

        val voiceEnabled = prefs.getBoolean(KEY_VOICE_ENABLED, true)
        if (voiceEnabled && ttsReady) {
            tts?.speak(speechMessage, TextToSpeech.QUEUE_FLUSH, null, "gate_alert_$now")
        }

        sendBroadcast(Intent(ACTION_GATE_UPDATE).apply {
            setPackage(packageName)
            putExtra(EXTRA_STATE, detectedState)
            putExtra(EXTRA_TIME, timeFormatted)
            putExtra(EXTRA_TEXT, "$title $text".trim())
        })
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
