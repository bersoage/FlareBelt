package app.flarebelt.bg

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.flarebelt.scan.Library
import java.util.concurrent.TimeUnit

/**
 * Indexación con la app cerrada (docs/REQUISITOS.md §2c), según Index → Indexación (beta 31):
 * - cada 1 h, 6 h o 24 h busca cambios en todas las fuentes;
 * - al enchufar un USB (si está prendido), busca en la memoria de la tele y los USB.
 * Las pausadas nunca se tocan: siguen pausadas hasta "Seguir".
 */
object Background {
    private const val PERIODIC = "indexacion-periodica"
    private const val USB = "indexacion-usb"

    /** Programa (o saca) la búsqueda periódica según Automática/Manual. Se puede llamar muchas veces. */
    fun schedule(ctx: Context) {
        val wm = runCatching { WorkManager.getInstance(ctx) }.getOrNull() ?: return
        val every = every(ctx)
        if (every < 60) { wm.cancelUniqueWork(PERIODIC); return }
        // Si cambió el intervalo, se reprograma; si no, sigue el que estaba (beta 31).
        val p = ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
        val policy = if (p.getInt("scheduledEvery", -1) == every) ExistingPeriodicWorkPolicy.KEEP else ExistingPeriodicWorkPolicy.UPDATE
        val req = PeriodicWorkRequestBuilder<IndexWorker>(every.toLong(), TimeUnit.MINUTES, (every / 6).toLong(), TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .setInitialDelay(every.toLong(), TimeUnit.MINUTES)
            .build()
        wm.enqueueUniquePeriodicWork(PERIODIC, policy, req)
        p.edit().putInt("scheduledEvery", every).apply()
    }

    fun usb(ctx: Context) {
        if (!ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE).getBoolean("reindexUsb", true)) return
        val req = OneTimeWorkRequestBuilder<IndexWorker>()
            .setInitialDelay(5, TimeUnit.SECONDS)
            .setInputData(workDataOf("usb" to true))
            .build()
        runCatching { WorkManager.getInstance(ctx).enqueueUniqueWork(USB, ExistingWorkPolicy.KEEP, req) }
    }

    /** Igual que Library.every (puede correr sin que la app haya arrancado). */
    private fun every(ctx: Context): Int {
        val p = ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
        return p.getInt("reindexEvery", if (p.getBoolean("reindexAuto", true)) 360 else 0)
    }
}

class IndexWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        Library.init(applicationContext)
        // Con aviso de Android, así no lo corta a los 10 minutos.
        runCatching { setForeground(getForegroundInfo()) }
        return runCatching { Library.background(onlyLocal = inputData.getBoolean("usb", false)) }
            .fold({ Result.success() }, { Result.retry() })
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val n = IndexService.notification(applicationContext)
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(IndexService.ID + 1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else ForegroundInfo(IndexService.ID + 1, n)
    }
}

/** Se enchufó un USB (o se montó una memoria): busca videos nuevos ahí. */
class UsbReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MEDIA_MOUNTED) Background.usb(ctx)
    }
}
