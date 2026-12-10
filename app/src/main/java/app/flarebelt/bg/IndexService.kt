package app.flarebelt.bg

import app.flarebelt.R
import app.flarebelt.t

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.flarebelt.MainActivity
import app.flarebelt.scan.Library
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Aviso de Android mientras se indexa (docs/REQUISITOS.md §2c): mantiene viva la indexación aunque se cierre la app.
 * Muestra cómo va, tiene "Pausar" y se va solo cuando no queda nada por hacer.
 */
class IndexService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var loop: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Library.init(this)
        if (intent?.action == PAUSE) Library.pauseAll()
        val ok = runCatching {
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, notification(this), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else startForeground(ID, notification(this))
        }.isSuccess
        if (!ok) { stopSelf(); return START_NOT_STICKY }
        if (loop?.isActive != true) loop = scope.launch {
            var idle = 0
            while (idle < 2) {
                delay(2_000)
                idle = if (Library.busy) 0 else idle + 1
                runCatching { getSystemService(NotificationManager::class.java).notify(ID, notification(this@IndexService)) }
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    /** Android 15 corta las tareas de este tipo después de unas horas: se pausa y sigue en la próxima. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        Library.pauseAll()
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ID = 14
        private const val CHANNEL = "indexacion"
        private const val PAUSE = "app.flarebelt.PAUSAR"

        /** Se llama cuando arranca un escaneo o TMDb. Si Android no deja (app en segundo plano), sigue sin aviso. */
        fun start(ctx: Context) {
            runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, IndexService::class.java)) }
        }

        fun channel(ctx: Context) {
            ctx.getSystemService(NotificationManager::class.java)?.createNotificationChannel(
                NotificationChannel(CHANNEL, t(R.string.indexing), NotificationManager.IMPORTANCE_LOW).apply {
                    description = t(R.string.ch_index_desc)
                },
            )
        }

        fun notification(ctx: Context): Notification {
            channel(ctx)
            val text = listOfNotNull(Library.status, Library.tmdb, Library.analyzing).joinToString("\n").ifBlank { t(R.string.searching_new_videos) }
            val open = PendingIntent.getActivity(
                ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val pause = PendingIntent.getService(
                ctx, 1, Intent(ctx, IndexService::class.java).setAction(PAUSE),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            return NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle(t(R.string.fb_indexing))
                .setContentText(text.lineSequence().first())
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .apply { if (Library.scanning || Library.analyzing != null) addAction(0, t(R.string.pause), pause) }
                .build()
        }
    }
}
