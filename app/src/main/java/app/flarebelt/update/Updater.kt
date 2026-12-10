package app.flarebelt.update

import app.flarebelt.R
import app.flarebelt.t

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

    /**
     * La última beta publicada. Primero la API de GitHub (trae la lista de cambios); si falla (por ejemplo 403 por el
     * límite de 60 consultas por hora por IP, que con CGNAT se gasta entre muchos clientes), plan B: la página
     * github.com/…/releases/latest, que redirige a la última beta y no tiene ese límite. Si fallan las dos, el error
     * dice la causa real.
     */
    suspend fun latest(): Result<Release> = withContext(Dispatchers.IO) {
        val api = runCatching { fromApi() }
        if (api.isSuccess) return@withContext api
        val web = runCatching { fromWeb() }
        if (web.isSuccess) return@withContext web
        Result.failure(java.io.IOException(
            "GitHub: " + (api.exceptionOrNull()?.message ?: "?") + " / página: " + (web.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName } ?: "?"),
        ))
    }

    private fun apkUrl(beta: Int) = "https://github.com/$REPO/releases/download/beta-$beta/FlareBelt-beta-$beta.apk"

    private fun fromApi(): Release {
        val c = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 10_000
            c.setRequestProperty("Accept", "application/vnd.github+json")
            c.setRequestProperty("User-Agent", "FlareBelt")
            val code = c.responseCode
            if (code != 200) {
                val limit = c.getHeaderField("X-RateLimit-Remaining") == "0"
                throw java.io.IOException(t(R.string.replied_x, code) + if (limit) t(R.string.rate_limit) else "")
            }
            val o = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            val beta = o.optString("tag_name").removePrefix("beta-").toIntOrNull() ?: throw java.io.IOException("etiqueta rara: ${o.optString("tag_name")}")
            val assets = o.optJSONArray("assets")
            var url = ""
            if (assets != null) for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name") == "FlareBelt-beta-$beta.apk") url = a.optString("browser_download_url")
            }
            return Release(beta, o.optString("body").trim(), url.ifEmpty { apkUrl(beta) })
        } finally {
            c.disconnect()
        }
    }

    /** github.com/…/releases/latest redirige a …/releases/tag/beta-N: de ahí sale el número. */
    private fun fromWeb(): Release {
        val c = URL("https://github.com/$REPO/releases/latest").openConnection() as HttpURLConnection
        try {
            c.instanceFollowRedirects = false
            c.requestMethod = "HEAD"
            c.connectTimeout = 10_000
            c.readTimeout = 10_000
            c.setRequestProperty("User-Agent", "FlareBelt")
            val code = c.responseCode
            val loc = c.getHeaderField("Location") ?: throw java.io.IOException(t(R.string.replied_no_redirect, code))
            val beta = loc.substringAfterLast("/").removePrefix("beta-").toIntOrNull() ?: throw java.io.IOException(t(R.string.odd_redirect))
            return Release(beta, "", apkUrl(beta))
        } finally {
            c.disconnect()
        }
    }

    private fun dir(ctx: Context) = File(ctx.cacheDir, "updates").apply { mkdirs() }

    /** Borra los APK viejos o a medio bajar. */
    fun cleanup(ctx: Context) {
        dir(ctx).listFiles()?.forEach { f ->
            val n = f.name.removePrefix("FlareBelt-beta-").removeSuffix(".apk").toIntOrNull()
            if (n == null || n <= installed || f.name.endsWith(".part")) f.delete()
        }
    }

    /** Baja el APK. [progress] recibe 0..100 (o -1 si no se sabe el tamaño). */
    suspend fun download(ctx: Context, r: Release, progress: (Int) -> Unit): Result<File> =
        downloadTo(ctx, r.apkUrl, "FlareBelt-beta-${r.beta}.apk", progress)

    /** Baja [url] a la carpeta de actualizaciones como [name] (también sirve para JustAnotherPlayer, beta 29). */
    suspend fun downloadTo(ctx: Context, url: String, name: String, progress: (Int) -> Unit): Result<File> = withContext(Dispatchers.IO) {
        val out = File(dir(ctx), name)
        val part = File(out.path + ".part")
        runCatching {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", "FlareBelt")
            try {
                if (c.responseCode != 200) throw java.io.IOException(t(R.string.github_replied, c.responseCode))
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
                if (total > 0 && done != total) throw java.io.IOException(t(R.string.download_cut))
                out.delete()
                if (!part.renameTo(out)) throw java.io.IOException(t(R.string.file_save_failed))
                out
            } finally {
                c.disconnect()
            }
        }.onFailure { part.delete() }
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

    /** Abre el instalador de Android con el APK bajado. Si la tele no entiende la forma normal, prueba la otra. */
    @Suppress("DEPRECATION")
    fun install(ctx: Context, apk: File): Result<Unit> = runCatching {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.updates", apk)
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK
        val tries = listOf(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(flags),
            Intent(Intent.ACTION_INSTALL_PACKAGE).setData(uri).addFlags(flags),
        )
        var last: Throwable? = null
        for (i in tries) {
            try { ctx.startActivity(i); return@runCatching } catch (e: Exception) { last = e }
        }
        throw last ?: IllegalStateException(t(R.string.no_installer))
    }
}
