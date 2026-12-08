package com.alokarya.fpstest

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast

object FpsMonitorLauncher {

    fun isDeveloperOptionsEnabled(context: Context): Boolean {
        return try {
            Settings.Global.getInt(
                context.contentResolver,
                Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,
                0
            ) == 1
        } catch (_: Exception) {
            false
        }
    }

    fun open(context: Context): Boolean {
        if (!isDeveloperOptionsEnabled(context)) {
            Toast.makeText(
                context,
                "Enable Developer Options first (Settings -> About phone -> tap OS/Build version 7 times).",
                Toast.LENGTH_LONG
            ).show()
            try {
                context.startActivity(
                    Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: Exception) {
                // Ignore if device info intent is unavailable
            }
            return false
        }

        // 1. Try Xiaomi / HyperOS built-in Power Monitor (Frame Rate Monitor Tools)
        val systemMonitorTargets = listOf(
            ComponentName(
                "com.miui.powerkeeper",
                "com.miui.powerkeeper.ui.PowerToolsActivity"
            ),
            ComponentName(
                "com.android.settings",
                "com.android.settings.development.PowerMonitorActivity"
            )
        )

        for (component in systemMonitorTargets) {
            try {
                val intent = Intent().apply {
                    this.component = component
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                return true
            } catch (_: Exception) {
                // Activity not present or marked exported="false" on newer HyperOS versions
            }
        }

        // 2. Fallback: Open standard Android Developer Options
        return try {
            val devIntent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(devIntent)
            Toast.makeText(
                context,
                "Scroll to Power monitor -> Frame Rate Monitor Tools -> Start",
                Toast.LENGTH_LONG
            ).show()
            true
        } catch (_: Exception) {
            Toast.makeText(context, "Could not open Developer Options.", Toast.LENGTH_SHORT).show()
            false
        }
    }
}
