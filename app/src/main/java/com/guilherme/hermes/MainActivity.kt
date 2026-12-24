package com.guilherme.hermes

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class MainActivity : ComponentActivity() {
    /** Text shared from another app ("Compartilhar" → Swallow), waiting to go into the box. */
    private var incoming by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        Engine.init(this)
        if (savedInstanceState == null) take(intent)
        askNotifications()
        // the build machine's test phone starts a real download this way (adb only, never from the app)
        intent?.getStringExtra("test_url")?.let { u ->
            Engine.enqueue(u, com.guilherme.hermes.shared.Choice.decode(intent.getStringExtra("test_choice")))
        }
        val demo = demoFor(intent?.getStringExtra("demo"))
        if (demo != null) Engine.demo()
        setContent {
            SwallowTheme {
                SwallowApp(incoming, { incoming = null }, demo)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        take(intent)
    }

    private fun take(i: Intent?) {
        if (i?.action == Intent.ACTION_SEND) {
            val t = i.getStringExtra(Intent.EXTRA_TEXT) ?: i.getStringExtra(Intent.EXTRA_SUBJECT)
            if (!t.isNullOrBlank()) incoming = t
        }
    }

    /** Screens the build machine photographs (opened with: am start … --es demo preview). */
    private fun demoFor(name: String?): Demo? {
        name ?: return null
        val MB = 1_048_576L
        val info = com.guilherme.hermes.shared.Info(
            "https://www.youtube.com/watch?v=demo", "Pôr do sol em Ouro Preto — timelapse 4K", "Viagem Lenta", "YouTube", 312.0, "demo:b",
            videos = listOf(2160 to 800, 1440 to 420, 1080 to 210, 720 to 95, 480 to 48, 360 to 30).map { com.guilherme.hermes.shared.VideoOpt(it.first, it.second * MB) },
            audioBytes = 5 * MB,
        )
        val ready = com.guilherme.hermes.shared.Probe.Ready(info)
        val c = com.guilherme.hermes.shared.Choice(com.guilherme.hermes.shared.Mode.Video, 720)
        return when (name) {
            "preview" -> Demo(info.source, ready, c.copy(start = 75.0, end = 140.0))
            "big" -> Demo(info.source, ready, c)
            "reading" -> Demo(info.source, com.guilherme.hermes.shared.Probe.Reading(info.source), c)
            else -> Demo("", com.guilherme.hermes.shared.Probe.Idle, c)
        }
    }

    /** The progress notification needs permission on Android 13+ (asked once). */
    private fun askNotifications() {
        if (Build.VERSION.SDK_INT < 33) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        val prefs = getSharedPreferences("hermes", MODE_PRIVATE)
        if (prefs.getBoolean("askedNotif", false)) return
        prefs.edit().putBoolean("askedNotif", true).apply()
        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
    }
}
