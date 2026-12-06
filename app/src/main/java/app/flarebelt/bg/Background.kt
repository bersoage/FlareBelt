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
 * Indexación con la app cerrada (docs/REQUISITOS.md §2c), solo en modo "Automática":
 * - cada 6 horas busca cambios en todas las fuentes;
 * - al enchufar un USB, busca en la memoria de la tele y los USB.
 * Las pausadas nunca se tocan: siguen pausadas hasta "Seguir".
 */
object Background {
    private const val PERIODIC = "indexacion-periodica"
    private const val USB = "indexacion-usb"

    /** Programa (o saca) la búsqueda periódica según Automática/Manual. Se puede llamar muchas veces. */
    fun schedule(ctx: Context) {
        val wm = runCatching { WorkManager.getInstance(ctx) }.getOrNull() ?: return
        if (!auto(ctx)) { wm.cancelUniqueWork(PERIODIC); wm.cancelUniqueWork(USB); return }
        val req = PeriodicWorkRequestBuilder<IndexWorker>(6, TimeUnit.HOURS, 1, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .setInitialDelay(1, TimeUnit.HOURS)
            .build()
        wm.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun usb(ctx: Context) {
        if (!auto(ctx)) return
        val req = OneTimeWorkRequestBuilder<IndexWorker>()
            .setInitialDelay(5, TimeUnit.SECONDS)
            .setInputData(workDataOf("usb" to true))
            .build()
        runCatching { WorkManager.getInstance(ctx).enqueueUniqueWork(USB, ExistingWorkPolicy.KEEP, req) }
    }

    private fun auto(ctx: Context) =
        ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE).getBoolean("reindexAuto", true)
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
