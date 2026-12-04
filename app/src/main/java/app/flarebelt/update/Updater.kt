package app.flarebelt.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import app.flarebelt.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Una beta publicada en GitHub Releases. */
data class Release(val beta: Int, val notes: String, val apkUrl: String)

/**
 * Actualizaciones desde GitHub Releases de bersoage/FlareBelt (repo público: sin token).
 * Al aceptar, baja el APK y abre el instalador de Android. No manda ningún dato.
 */
object Updater {
    private const val REPO = "bersoage/FlareBelt"

    val installed: Int get() = BuildConfig.BETA

    /** La última beta publicada, o null si no se pudo consultar. */
    suspend fun latest(): Release? = withContext(Dispatchers.IO) {
        runCatching {
            val c = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 10_000
                c.readTimeout = 10_000
                c.setRequestProperty("Accept", "application/vnd.github+json")
                c.setRequestProperty("User-Agent", "FlareBelt")
                if (c.responseCode != 200) return@runCatching null
                val o = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                val beta = o.optString("tag_name").removePrefix("beta-").toIntOrNull() ?: return@runCatching null
                val assets = o.optJSONArray("assets")
                var url = ""
                if (assets != null) for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    if (a.optString("name") == "FlareBelt-beta-$beta.apk") url = a.optString("browser_download_url")
                }
                if (url.isEmpty()) url = "https://github.com/$REPO/releases/download/beta-$beta/FlareBelt-beta-$beta.apk"
                Release(beta, o.optString("body").trim(), url)
            } finally {
                c.disconnect()
            }
        }.getOrNull()
    }

    private fun dir(ctx: Context) = File(ctx.cacheDir, "updates").apply { mkdirs() }

    /** Borra los APK viejos o a medio bajar. */
    fun cleanup(ctx: Context) {
        dir(ctx).listFiles()?.forEach { f ->
            val n = f.name.removePrefix("FlareBelt-beta-").removeSuffix(".apk").toIntOrNull()
            if (n == null || n <= installed || f.name.endsWith(".part")) f.delete()
        }
    }

    /** Baja el APK. [progress] recibe 0..100 (o -1 si no se sabe el tamaño). null = falló. */
    suspend fun download(ctx: Context, r: Release, progress: (Int) -> Unit): File? = withContext(Dispatchers.IO) {
        val out = File(dir(ctx), "FlareBelt-beta-${r.beta}.apk")
        val part = File(out.path + ".part")
        runCatching {
            val c = URL(r.apkUrl).openConnection() as HttpURLConnection
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", "FlareBelt")
            try {
                if (c.responseCode != 200) return@runCatching null
                val total = c.contentLengthLong
                var done = 0L
                var last = -2
                c.inputStream.use { inp ->
                    part.outputStream().use { o ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = inp.read(buf)
                            if (n < 0) break
                            o.write(buf, 0, n)
                            done += n
                            val pct = if (total > 0) (done * 100 / total).toInt() else -1
                            if (pct != last) { last = pct; progress(pct) }
                        }
                    }
                }
                if (total > 0 && done != total) return@runCatching null
                out.delete()
                if (!part.renameTo(out)) return@runCatching null
                out
            } finally {
                c.disconnect()
            }
        }.getOrNull().also { if (it == null) part.delete() }
    }

    /** ¿Android ya deja que FlareBelt instale apps? (se acepta una sola vez) */
    fun canInstall(ctx: Context): Boolean = ctx.packageManager.canRequestPackageInstalls()

    /** Abre el ajuste para permitir instalar apps (en algunas TV no existe: se abre la info de la app). */
    fun openInstallPermission(ctx: Context) {
        val pkg = Uri.parse("package:${ctx.packageName}")
        val ok = runCatching {
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
        }.getOrDefault(false)
        if (!ok) runCatching {
            ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /** Abre el instalador de Android con el APK bajado. */
    fun install(ctx: Context, apk: File): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.updates", apk)
        val i = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
        true
    }.getOrDefault(false)
}
