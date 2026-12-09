package com.facelock.app

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private lateinit var toggleButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.statusText)
        toggleButton = findViewById(R.id.serviceToggleButton)
        val usageButton: Button = findViewById(R.id.usagePermissionButton)
        val overlayButton: Button = findViewById(R.id.overlayPermissionButton)
        val recycler: RecyclerView = findViewById(R.id.appList)

        recycler.layoutManager = LinearLayoutManager(this)
        recycler.adapter = AppListAdapter(loadApps()) { app, locked ->
            LockPrefs.setLocked(this, app.packageName, locked)
        }

        usageButton.setOnClickListener {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
        overlayButton.setOnClickListener {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        }
        toggleButton.setOnClickListener {
            if (LockService.isRunning) {
                stopService(Intent(this, LockService::class.java))
            } else {
                if (Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
                ) {
                    requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
                }
                ContextCompat.startForegroundService(this, Intent(this, LockService::class.java))
            }
            toggleButton.postDelayed({ refreshStatus() }, 600)
        }
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    private fun refreshStatus() {
        val usage = hasUsageAccess()
        val overlay = Settings.canDrawOverlays(this)
        val running = LockService.isRunning
        statusText.text = buildString {
            append(if (usage) "✓ " else "✗ ").append("גישה לנתוני שימוש\n")
            append(if (overlay) "✓ " else "✗ ").append("תצוגה מעל אפליקציות אחרות\n")
            append(if (running) "✓ " else "✗ ").append("שירות הנעילה פעיל")
        }
        toggleButton.text = if (running) "כבה את הנעילה" else "הפעל את הנעילה"
    }

    private fun hasUsageAccess(): Boolean {
        val appOps = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun loadApps(): List<AppInfo> {
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .map {
                AppInfo(
                    it.activityInfo.packageName,
                    it.loadLabel(pm).toString(),
                    it.loadIcon(pm)
                )
            }
            .filter { it.packageName != packageName }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }
}
