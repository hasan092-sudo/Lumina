package com.shahriar.lumina

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

class LuminaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashGuard.install(this)
    }
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Low memory: drop display caches instead of dying on next decode.
        if (level >= TRIM_MEMORY_RUNNING_LOW) {
            WallpaperStore.clearCaches(); GalleryCards.clear()
        }
    }
}

object Channels {
    const val SERVICE = "lumina_service"
    const val LOCK = "lumina_lock"
    fun ensure(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(SERVICE, "Lumina effect", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Quiet notice while the liquid-glass lock clock is on"
            setShowBadge(false)
        })
        nm.createNotificationChannel(NotificationChannel(LOCK, "Lock clock", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Shows the liquid-glass clock when the screen turns on"
            setShowBadge(false); enableVibration(false); setSound(null, null)
        })
    }
}

object TriggerControl {
    fun start(context: Context) {
        // Only run when Lumina lock chrome is actually opted in. In the
        // picture+Wiggle scope the phone's own clock runs, and a sticky
        // foreground service crash-looping was a prime suspect for
        // "second launch cannot enter the app".
        val s = runCatching { SettingsStore(context).load() }.getOrNull()
        if (s == null || !s.enabled || !s.lockChromeOn) { stop(context); return }
        runCatching {
            Channels.ensure(context)
            ContextCompat.startForegroundService(context, Intent(context, TriggerService::class.java))
        }
    }
    fun stop(context: Context) {
        context.stopService(Intent(context, TriggerService::class.java))
        context.getSystemService(NotificationManager::class.java)?.cancel(TriggerService.LOCK_NOTIFICATION_ID)
    }
    fun isRunning(context: Context): Boolean = TriggerService.running
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val s = runCatching { SettingsStore(context).load() }.getOrNull()
        if (s != null && s.enabled && s.lockChromeOn) {
            runCatching { TriggerControl.start(context) }
        }
    }
}

/**
 * Watches for screen-on and launches the lock clock through a full-screen
 * intent notification (the correct Android 10+ route from the background).
 * No wake-lock is held; the activity itself turns the screen on.
 */
class TriggerService : Service() {
    companion object {
        @Volatile var running = false
        const val LOCK_NOTIFICATION_ID = 2002
        private const val SERVICE_NOTIFICATION_ID = 2001
    }

    private val cycle = WakeCycle()
    private var receiver: BroadcastReceiver? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        // A foreground-service start failure (OEM restrictions, missing
        // permission) must stop this service, never kill the process
        // in a sticky restart loop that blocks entering the app.
        runCatching { startTrigger() }.onFailure { running = false; stopSelf() }
    }

    private fun startTrigger() {
        val s = SettingsStore(this).load()
        if (!s.enabled || !s.lockChromeOn) { stopSelf(); return }
        Channels.ensure(this)
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(this, Channels.SERVICE)
            .setSmallIcon(R.drawable.ic_fingerprint)
            .setContentTitle("Lumina is on")
            .setContentText("Liquid-glass clock will appear when the screen turns on. Tap to open.")
            .setContentIntent(openApp)
            .setOngoing(true).setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(SERVICE_NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(SERVICE_NOTIFICATION_ID, notification)
        }
        val r = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    Intent.ACTION_SCREEN_ON -> {
                        val st = SettingsStore(this@TriggerService).load()
                        // Phone's own lock clock runs unless he opted into
                        // Lumina lock chrome (v2.1).
                        if (cycle.onScreenOn(st.enabled && st.lockChromeOn)) launchLockClock()
                    }
                    Intent.ACTION_USER_PRESENT -> {
                        cycle.onUserPresent()
                        getSystemService(NotificationManager::class.java)?.cancel(LOCK_NOTIFICATION_ID)
                    }
                    Intent.ACTION_SCREEN_OFF -> {
                        cycle.onScreenOff()
                        getSystemService(NotificationManager::class.java)?.cancel(LOCK_NOTIFICATION_ID)
                    }
                }
            }
        }
        receiver = r
        registerReceiver(r, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        })
        running = true
    }

    private fun launchLockClock() {
        val lockIntent = Intent(this, LockActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pending = PendingIntent.getActivity(
            this, 1, lockIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(this, Channels.LOCK)
            .setSmallIcon(R.drawable.ic_fingerprint)
            .setContentTitle("Lumina")
            .setContentText("Liquid-glass clock")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(pending, true)
            .setContentIntent(pending)
            .setAutoCancel(true).setSilent(true).setOngoing(false)
            .setTimeoutAfter(30_000)
            .build()
        runCatching {
            getSystemService(NotificationManager::class.java)?.notify(LOCK_NOTIFICATION_ID, notification)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val s = runCatching { SettingsStore(this).load() }.getOrNull()
        if (s == null || !s.enabled || !s.lockChromeOn) { stopSelf(); return START_NOT_STICKY }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        receiver?.let { runCatching { unregisterReceiver(it) } }
        receiver = null
        getSystemService(NotificationManager::class.java)?.cancel(LOCK_NOTIFICATION_ID)
        super.onDestroy()
    }
}
