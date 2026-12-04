package app.flarebelt.scan

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.Settings
import java.io.File

/** Un volumen montado: la memoria de la tele o un USB. [id] es estable ("interna" o el UUID del USB). */
data class Volume(val id: String, val name: String, val dir: File, val usb: Boolean)

object Volumes {
    const val INTERNAL = "interna"

    fun list(ctx: Context): List<Volume> {
        val sm = ctx.getSystemService(StorageManager::class.java) ?: return emptyList()
        return sm.storageVolumes.mapNotNull { v ->
            val state = v.state
            if (state != Environment.MEDIA_MOUNTED && state != Environment.MEDIA_MOUNTED_READ_ONLY) return@mapNotNull null
            val dir = v.directory ?: return@mapNotNull null
            val id = if (v.isPrimary) INTERNAL else (v.uuid ?: return@mapNotNull null)
            Volume(id, v.getDescription(ctx) ?: id, dir, !v.isPrimary)
        }
    }

    /** Dónde está montado hoy el volumen [id] (cambia entre enchufadas), o null si no está. */
    fun dirOf(ctx: Context, id: String): File? = list(ctx).firstOrNull { it.id == id }?.dir

    /** Permiso para leer videos: en Android 11/12 "almacenamiento", en 13+ "videos". */
    val readPermission: String
        get() = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_EXTERNAL_STORAGE

    fun canRead(ctx: Context): Boolean =
        Environment.isExternalStorageManager() ||
            ctx.checkSelfPermission(readPermission) == PackageManager.PERMISSION_GRANTED

    /** Plan B: "Acceso a todos los archivos" (en muchas TV esta pantalla no existe: se abre la info de la app). */
    fun openAllFilesAccess(ctx: Context) {
        val pkg = Uri.parse("package:${ctx.packageName}")
        val ok = runCatching {
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
        }.getOrDefault(false)
        if (!ok) runCatching {
            ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
