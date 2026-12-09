package com.facelock.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat

class LockService : Service() {

    companion object {
        @Volatile
        var isRunning = false
            private set

        @Volatile
        private var lockShowing = false

        @Volatile
        private var unlockedApp: String? = null

        fun markUnlocked(packageName: String?) {
            if (packageName != null) unlockedApp = packageName
        }

        fun lockDismissed() {
            lockShowing = false
        }
    }

    @Volatile
    private var running = false
    private var worker: Thread? = null
    private var lastForeground: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        val notification = buildNotification()
        val type = if (Build.VERSION.SDK_INT >= 34) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, 1, notification, type)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (running) return START_STICKY
        running = true
        isRunning = true
        worker = Thread { watchLoop() }.also { it.start() }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        isRunning = false
        unlockedApp = null
        worker?.interrupt()
        worker = null
        super.onDestroy()
    }

    private fun watchLoop() {
        while (running) {
            try {
                val foreground = foregroundApp()
                if (foreground != null) {
                    if (foreground != lastForeground) {
                        lastForeground = foreground
                        if (unlockedApp != null && unlockedApp != foreground) {
                            unlockedApp = null
                        }
                    }
                    if (foreground != packageName &&
                        !lockShowing &&
                        unlockedApp != foreground &&
                        LockPrefs.isLocked(this, foreground)
                    ) {
                        showLock(foreground)
                    }
                }
                Thread.sleep(700)
            } catch (e: InterruptedException) {
                return
            } catch (t: Throwable) {
                Thread.sleep(1500)
            }
        }
    }

    private fun showLock(target: String) {
        lockShowing = true
        val intent = Intent(this, LockActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        intent.putExtra(LockActivity.EXTRA_PACKAGE, target)
        startActivity(intent)
    }

    @Suppress("DEPRECATION")
    private fun foregroundApp(): String? {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(now - 5000, now)
        val event = UsageEvents.Event()
        var result: String? = null
        var lastTime = 0L
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND ||
                event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
            ) {
                if (event.timeStamp >= lastTime) {
                    lastTime = event.timeStamp
                    result = event.packageName
                }
            }
        }
        if (result == null) {
            val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 5000, now)
            result = stats?.maxByOrNull { it.lastTimeUsed }?.packageName
        }
        return result
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            "lock_service",
            "שירות הנעילה",
            NotificationManager.IMPORTANCE_LOW
        )
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, "lock_service")
            .setContentTitle("נעילת אפליקציות פעילה")
            .setContentText("האפליקציות שבחרת מוגנות בזיהוי פנים")
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setOngoing(true)
            .build()
}
