package com.example.kanjiwidget

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val view = TextView(this).apply {
            text = "Kanji Widget ist installiert.\n\n" +
                "Halte auf dem Homescreen eine freie Fläche gedrückt, " +
                "wähle \"Widgets\" und ziehe \"Kanji Widget\" auf den Bildschirm."
            textSize = 18f
            setPadding(48, 120, 48, 48)
        }
        setContentView(view)
        enqueueKanjiUpdate(this)
    }
}
