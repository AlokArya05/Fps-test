package com.alokarya.fpstest

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {

    companion object {
        const val EXTRA_AUTO_LAUNCH = "extra_auto_launch"
    }

    private lateinit var statusText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // If triggered from the Quick Settings Tile, jump straight to the system monitor
        if (intent?.getBooleanExtra(EXTRA_AUTO_LAUNCH, false) == true) {
            FpsMonitorLauncher.open(this)
            finish()
            return
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(64, 64, 64, 64)
            setBackgroundColor(Color.parseColor("#0F1115"))
        }

        val title = TextView(this).apply {
            text = "System FPS Monitor"
            textSize = 24f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        statusText = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.parseColor("#A0A8B8"))
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 48)
        }

        val launchButton = Button(this).apply {
            text = "Open Built-in FPS Monitor"
            textSize = 16f
            setTextColor(Color.WHITE)
            isAllCaps = false
            setPadding(48, 32, 48, 32)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2563EB"))
                cornerRadius = 32f
            }
            setOnClickListener {
                FpsMonitorLauncher.open(this@MainActivity)
            }
        }

        val tipText = TextView(this).apply {
            text = "Tip: Add the 'FPS Monitor' tile to your Quick Settings panel to launch it from inside games."
            textSize = 13f
            setTextColor(Color.parseColor("#6B7280"))
            gravity = Gravity.CENTER
            setPadding(0, 48, 0, 0)
        }

        root.addView(title)
        root.addView(statusText)
        root.addView(launchButton)
        root.addView(tipText)
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        val devEnabled = FpsMonitorLauncher.isDeveloperOptionsEnabled(this)
        statusText.text = if (devEnabled) {
            "Developer Options: Enabled\nUses Android's built-in hardware frame monitor (no root or Shizuku)."
        } else {
            "Developer Options: Disabled\nTap the button below to enable it in About Phone."
        }
    }
}
