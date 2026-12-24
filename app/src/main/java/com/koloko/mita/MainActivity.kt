package com.koloko.mita

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("MitaPrefs", Context.MODE_PRIVATE)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#12121A"))
            setPadding(60, 60, 60, 60)
        }

        val title = TextView(this).apply {
            text = "MITA AI ASSISTANT"
            setTextColor(Color.parseColor("#00E5FF"))
            textSize = 24f
            gravity = Gravity.CENTER
        }

        val subtitle = TextView(this).apply {
            text = "Кыргызча • Орусча • English\n"
            setTextColor(Color.parseColor("#A0A0B8"))
            textSize = 14f
            gravity = Gravity.CENTER
        }

        val etApiKey = EditText(this).apply {
            hint = "Gemini API Key киргиз..."
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            setBackgroundColor(Color.parseColor("#1E1E2C"))
            setPadding(40, 40, 40, 40)
            setText(prefs.getString("gemini_key", ""))
        }

        val btnSaveKey = Button(this).apply {
            text = "Ачкычты сактоо"
            setBackgroundColor(Color.parseColor("#2D2D44"))
            setTextColor(Color.WHITE)
        }

        val btnStartMita = Button(this).apply {
            text = "МИТАНЫ ЭКРАНГА ЧЫГАРУУ"
            setBackgroundColor(Color.parseColor("#00B8D4"))
            setTextColor(Color.BLACK)
        }

        layout.addView(title)
        layout.addView(subtitle)
        layout.addView(etApiKey)
        layout.addView(btnSaveKey)
        layout.addView(btnStartMita)
        setContentView(layout)

        btnSaveKey.setOnClickListener {
            val key = etApiKey.text.toString().trim()
            prefs.edit().putString("gemini_key", key).apply()
            Toast.makeText(this, "API ачкыч сакталды!", Toast.LENGTH_SHORT).show()
        }

        btnStartMita.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
                Toast.makeText(this, "Экрандын үстүнөн көрсөтүүгө уруксат бер!", Toast.LENGTH_LONG).show()
            } else if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 101)
            } else {
                startForegroundService(Intent(this, OverlayService::class.java))
                moveTaskToBack(true)
            }
        }
    }
}
