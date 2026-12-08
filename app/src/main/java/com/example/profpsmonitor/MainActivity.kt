package com.example.profpsmonitor

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("fps_prefs", Context.MODE_PRIVATE)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 100)
            }
        }

        val root = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#121318"))
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 64, 48, 64)
        }

        val title = TextView(this).apply {
            text = "PRO FPS & SYSTEM HUD"
            textSize = 22f
            setTextColor(Color.parseColor("#00E676"))
            setPadding(0, 0, 0, 16)
        }

        val subtitle = TextView(this).apply {
            text = "• Tap the floating HUD to switch between Mini Pill & Live Graph.\n• Use the notification bar to Lock Touch (100% click-through during games)."
            textSize = 14f
            setTextColor(Color.LTGRAY)
            setPadding(0, 0, 0, 48)
        }

        val startBtn = Button(this).apply {
            text = "START / UPDATE HUD OVERLAY"
            setBackgroundColor(Color.parseColor("#00C853"))
            setTextColor(Color.BLACK)
            setOnClickListener { checkPermissionAndStart() }
        }

        val lockBtn = Button(this).apply {
            text = "TOGGLE CLICK-THROUGH LOCK"
            setOnClickListener {
                if (ProFpsOverlayService.isServiceRunning) {
                    startService(Intent(this@MainActivity, ProFpsOverlayService::class.java).apply {
                        action = ProFpsOverlayService.ACTION_TOGGLE_LOCK
                    })
                    Toast.makeText(this@MainActivity, "Toggled HUD Touch Lock", Toast.LENGTH_SHORT).show()
                }
            }
        }

        val stopBtn = Button(this).apply {
            text = "STOP HUD OVERLAY"
            setBackgroundColor(Color.parseColor("#D50000"))
            setTextColor(Color.WHITE)
            setOnClickListener {
                stopService(Intent(this@MainActivity, ProFpsOverlayService::class.java))
            }
        }

        val scaleLabel = TextView(this).apply {
            text = "HUD Size Scale"
            setTextColor(Color.WHITE)
            setPadding(0, 48, 0, 8)
        }
        val scaleSeek = SeekBar(this).apply {
            max = 100
            progress = ((prefs.getFloat("text_scale", 1.0f) - 0.7f) * 100).toInt()
            setOnSeekBarChangeListener(simpleSeekListener { p ->
                prefs.edit().putFloat("text_scale", 0.7f + (p / 100f)).apply()
                notifyConfigChanged()
            })
        }

        val alphaLabel = TextView(this).apply {
            text = "Background Opacity"
            setTextColor(Color.WHITE)
            setPadding(0, 32, 0, 8)
        }
        val alphaSeek = SeekBar(this).apply {
            max = 255
            progress = prefs.getInt("bg_alpha", 200)
            setOnSeekBarChangeListener(simpleSeekListener { p ->
                prefs.edit().putInt("bg_alpha", p).apply()
                notifyConfigChanged()
            })
        }

        val intervalLabel = TextView(this).apply {
            text = "Refresh Speed (250ms Fast - 1000ms Smooth)"
            setTextColor(Color.WHITE)
            setPadding(0, 32, 0, 8)
        }
        val intervalSeek = SeekBar(this).apply {
            max = 750
            progress = prefs.getInt("update_interval_ms", 500) - 250
            setOnSeekBarChangeListener(simpleSeekListener { p ->
                prefs.edit().putInt("update_interval_ms", 250 + p).apply()
                notifyConfigChanged()
            })
        }

        container.apply {
            addView(title)
            addView(subtitle)
            addView(startBtn)
            addView(Space(context).apply { minimumHeight = 24 })
            addView(lockBtn)
            addView(Space(context).apply { minimumHeight = 24 })
            addView(stopBtn)
            addView(scaleLabel)
            addView(scaleSeek)
            addView(alphaLabel)
            addView(alphaSeek)
            addView(intervalLabel)
            addView(intervalSeek)
        }

        root.addView(container)
        setContentView(root)
    }

    private fun notifyConfigChanged() {
        if (ProFpsOverlayService.isServiceRunning) {
            startService(Intent(this, ProFpsOverlayService::class.java).apply {
                action = ProFpsOverlayService.ACTION_UPDATE_CONFIG
            })
        }
    }

    private fun simpleSeekListener(onChanged: (Int) -> Unit) = object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
            if (fromUser) onChanged(progress)
        }
        override fun onStartTrackingTouch(seekBar: SeekBar?) {}
        override fun onStopTrackingTouch(seekBar: SeekBar?) {}
    }

    private fun checkPermissionAndStart() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Grant 'Display over other apps' permission", Toast.LENGTH_LONG).show()
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
        } else {
            val intent = Intent(this, ProFpsOverlayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
        }
    }
}
