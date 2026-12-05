package com.example.caldavcalendar.probe

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView

/** Минимальное приложение-зонд: проверяет, устанавливается ли APK на устройстве вообще. */
class ProbeActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val view = TextView(this).apply {
            text = "CalDAV Probe\n\nAPK устанавливается.\nПакет: com.example.caldavcalendar.probe"
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
        }
        setContentView(view)
    }
}