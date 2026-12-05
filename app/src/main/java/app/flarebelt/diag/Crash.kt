package app.flarebelt.diag

import android.content.Context
import android.os.Build
import app.flarebelt.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Caja negra: si FlareBelt se cierra por un error, lo guarda y la próxima vez que se abre lo muestra
 * (para sacarle una foto y pasárselo a quien la arregla). No manda nada a ningún lado.
 */
object Crash {
    private fun file(ctx: Context) = File(ctx.filesDir, "ultimo-error.txt")

    fun install(ctx: Context) {
        val app = ctx.applicationContext
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { save(app, "Se cerró en el hilo «${t.name}»", e) }
            prev?.uncaughtException(t, e)
        }
    }

    /** También se usa para errores atrapados que conviene ver completos. */
    fun save(ctx: Context, what: String, e: Throwable) {
        val sw = StringWriter()
        e.printStackTrace(PrintWriter(sw))
        val head = "FlareBelt beta ${BuildConfig.BETA} · Android ${Build.VERSION.RELEASE} · ${Build.MANUFACTURER} ${Build.MODEL}\n" +
            SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale("es")).format(Date()) + "\n$what\n\n"
        file(ctx).writeText(head + sw.toString().take(6000))
    }

    fun pending(ctx: Context): String? = file(ctx).takeIf { it.exists() }?.readText()
    fun clear(ctx: Context) { file(ctx).delete() }
}
