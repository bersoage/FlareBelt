package app.flarebelt.bg

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.flarebelt.R
import app.flarebelt.t

/**
 * Beta 131: mientras el reproductor muestra un video, FlareBelt es el que se lo pasa (StreamServer). En los teléfonos
 * Android congela las apps de atrás y, al adelantar, nadie contestaba: buffer en cero. Este aviso mantiene a FlareBelt
 * despierto (y al wifi en alto rendimiento) desde que se abre el reproductor hasta que se vuelve de él.
 */
class StreamService : Service() {
    private var wifi: WifiManager.WifiLock? = null
    private var cpu: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val ok = runCatching {
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, notification(this), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else startForeground(ID, notification(this))
        }.isSuccess
        if (!ok) { stopSelf(); return START_NOT_STICKY }
        runCatching {
            if (wifi == null) wifi = applicationContext.getSystemService(WifiManager::class.java)
                ?.createWifiLock(@Suppress("DEPRECATION") WifiManager.WIFI_MODE_FULL_HIGH_PERF, "flarebelt:stream")
                ?.apply { setReferenceCounted(false); acquire() }
        }
        runCatching {
            if (cpu == null) cpu = getSystemService(PowerManager::class.java)
                ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "flarebelt:stream")
                ?.apply { setReferenceCounted(false); acquire(MAX_MS) }
        }
        return START_NOT_STICKY
    }

    /** Android 15 corta los avisos de este tipo después de unas horas. */
    override fun onTimeout(startId: Int, fgsType: Int) = stopSelf()

    override fun onDestroy() {
        runCatching { wifi?.takeIf { it.isHeld }?.release() }
        runCatching { cpu?.takeIf { it.isHeld }?.release() }
        wifi = null; cpu = null
        super.onDestroy()
    }

    companion object {
        const val ID = 15
        private const val CHANNEL = "reproduccion"
        private const val MAX_MS = 6 * 60 * 60 * 1000L

        /** Al abrir el reproductor (la app todavía está adelante, así que Android lo deja). */
        fun start(ctx: Context) {
            runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, StreamService::class.java)) }
        }

        /** Al volver del reproductor. */
        fun stop(ctx: Context) {
            runCatching { ctx.stopService(Intent(ctx, StreamService::class.java)) }
        }

        private fun notification(ctx: Context): Notification {
            ctx.getSystemService(NotificationManager::class.java)?.createNotificationChannel(
                NotificationChannel(CHANNEL, t(R.string.ch_stream), NotificationManager.IMPORTANCE_LOW).apply {
                    description = t(R.string.ch_stream_desc)
                },
            )
            return NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(t(R.string.stream_playing))
                .setContentText(t(R.string.stream_playing_text))
                .setOngoing(true)
                .setSilent(true)
                .build()
        }
    }
}
