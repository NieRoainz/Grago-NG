package dev.grago.ng

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat

class KaliInstallService : Service() {
    companion object {
        const val ACTION_PROGRESS = "dev.grago.ng.KALI_INSTALL_PROGRESS"
        const val ACTION_DONE = "dev.grago.ng.KALI_INSTALL_DONE"
        const val EXTRA_VARIANT = "variant"
        const val EXTRA_DESTINATION = "destination"
        const val EXTRA_STAGE = "stage"
        const val EXTRA_PERCENT = "percent"
        const val EXTRA_SUCCESS = "success"
        const val EXTRA_MESSAGE = "message"
        private const val CHANNEL_ID = "grago_kali_install"
        private const val NOTIFICATION_ID = 4102
    }

    @Volatile private var running = false

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Kali rootfs installation", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (running) return START_NOT_STICKY
        val variantName = intent?.getStringExtra(EXTRA_VARIANT)
        val destination = intent?.getStringExtra(EXTRA_DESTINATION)
        val variant = runCatching { KaliVariant.valueOf(variantName ?: "") }.getOrNull()
        if (variant == null || destination.isNullOrBlank()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        running = true
        startForeground(NOTIFICATION_ID, notification("Preparing Kali ${variant.label}…", 0, false))
        Thread {
            val power = getSystemService(POWER_SERVICE) as PowerManager
            val wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GragoNG:KaliInstall").apply {
                setReferenceCounted(false)
                acquire(4L * 60L * 60L * 1000L)
            }
            val result = try {
                KaliRootfsInstaller.install(this, variant, destination) { progress ->
                getSystemService(NotificationManager::class.java).notify(
                    NOTIFICATION_ID,
                    notification(progress.stage, progress.percent.coerceAtLeast(0), progress.percent >= 0)
                )
                sendBroadcast(Intent(ACTION_PROGRESS).setPackage(packageName).apply {
                    putExtra(EXTRA_STAGE, progress.stage)
                    putExtra(EXTRA_PERCENT, progress.percent)
                })
                }
            } catch (e: Exception) {
                RootResult(false, e.message ?: "Unexpected installer service error.")
            } finally {
                if (wakeLock.isHeld) wakeLock.release()
            }
            sendBroadcast(Intent(ACTION_DONE).setPackage(packageName).apply {
                putExtra(EXTRA_SUCCESS, result.success)
                putExtra(EXTRA_MESSAGE, result.output)
                putExtra(EXTRA_DESTINATION, destination)
            })
            running = false
            getSystemService(NotificationManager::class.java).notify(
                NOTIFICATION_ID,
                notification(if (result.success) "Kali installation complete" else "Kali installation failed", 100, true)
            )
            stopForeground(STOP_FOREGROUND_DETACH)
            stopSelf(startId)
        }.apply { isDaemon = true; start() }
        return START_NOT_STICKY
    }

    private fun notification(title: String, progress: Int, determinate: Boolean): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Grago-NG")
            .setContentText(title)
            .setOngoing(running)
            .setOnlyAlertOnce(true)
            .setProgress(100, progress, !determinate)
            .build()

    override fun onBind(intent: Intent?): IBinder? = null
}
