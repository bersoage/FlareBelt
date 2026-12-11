package app.flarebelt.widget

import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.flarebelt.MainActivity
import app.flarebelt.R
import app.flarebelt.play.Player
import app.flarebelt.scan.Library
import app.flarebelt.scan.SoonRepo
import app.flarebelt.simkl.Simkl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Widgets del teléfono (beta 86): uno por cada lista de [Board.Kind]. */
object Widgets {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val providers = mapOf(
        Board.Kind.NEXT to NextWidget::class.java,
        Board.Kind.SOON to SoonWidget::class.java,
        Board.Kind.MOVIES to MoviesWidget::class.java,
        Board.Kind.COMING to ComingWidget::class.java,
    )

    /** Con la app cerrada, el widget arranca lo mínimo para leer el índice y Simkl. */
    @Volatile private var ready = false
    fun ensure(ctx: Context) {
        if (ready) return
        synchronized(this) {
            if (ready) return
            if (!Library.ready) Library.init(ctx)
            if (!Simkl.ready) Simkl.init(ctx)
            if (!SoonRepo.ready) SoonRepo.init(ctx)
            ready = true
        }
    }

    /** Vuelve a dibujar todos los widgets (después de sincronizar, marcar o cerrar la app). */
    fun updateAll(ctx: Context) {
        val app = ctx.applicationContext
        HomeChannels.updateAll(app) // Beta 133: y las filas de la pantalla de inicio de la tele.
        val m = AppWidgetManager.getInstance(app) ?: return
        for ((kind, cls) in providers) {
            val ids = runCatching { m.getAppWidgetIds(ComponentName(app, cls)) }.getOrNull() ?: continue
            if (ids.isEmpty()) continue
            ids.forEach { draw(app, m, it, kind) }
            m.notifyAppWidgetViewDataChanged(ids, R.id.wList)
        }
    }

    fun draw(ctx: Context, m: AppWidgetManager, id: Int, kind: Board.Kind) {
        ensure(ctx)
        val open = PendingIntent.getActivity(
            ctx, 100 + kind.ordinal, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val v: RemoteViews
        if (!Simkl.connected) {
            // Sin sesión: lo dice e invita a conectar (abre Ajustes con el código de Simkl).
            v = RemoteViews(ctx.packageName, R.layout.widget_login)
            v.setTextViewText(R.id.wTitle, kind.title)
            val login = PendingIntent.getActivity(
                ctx, 200 + kind.ordinal,
                Intent(ctx, MainActivity::class.java).putExtra(WidgetNav.EXTRA, WidgetNav.LOGIN)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            v.setOnClickPendingIntent(R.id.wLogin, login)
        } else {
            v = RemoteViews(ctx.packageName, R.layout.widget_list)
            v.setTextViewText(R.id.wTitle, kind.title)
            v.setTextViewText(R.id.wEmpty, kind.empty)
            val svc = Intent(ctx, BoardService::class.java)
                .putExtra(KIND, kind.name)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            svc.data = Uri.parse("flarebelt://widget/${kind.name}/$id")
            v.setRemoteAdapter(R.id.wList, svc)
            v.setEmptyView(R.id.wList, R.id.wEmpty)
            val tap = PendingIntent.getActivity(
                ctx, 300 + kind.ordinal, Intent(ctx, WidgetActivity::class.java).putExtra(KIND, kind.name),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            v.setPendingIntentTemplate(R.id.wList, tap)
        }
        v.setOnClickPendingIntent(R.id.wHead, open)
        m.updateAppWidget(id, v)
    }

    /** Tocaron el cuadrito: vista acá primero, después a Simkl. */
    fun mark(ctx: Context, kind: Board.Kind, rowId: String, key: String) {
        ensure(ctx)
        val app = ctx.applicationContext
        scope.launch {
            runCatching { Player.mark(key, true) }
            Board.drop(app, kind, rowId)
            updateAll(app)
            Simkl.syncNow()
        }
    }

    // ------------------------------------------------------------------ Pósters

    /** Bajado una vez y guardado en el caché, achicado y con las puntas redondeadas. */
    fun poster(ctx: Context, url: String): Bitmap? {
        if (url.isBlank() || !url.startsWith("https://")) return null
        val dir = File(ctx.cacheDir, "widget").apply { mkdirs() }
        val name = MessageDigest.getInstance("MD5").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
        val f = File(dir, name)
        if (!f.exists()) {
            runCatching {
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 10_000; c.readTimeout = 15_000
                c.setRequestProperty("User-Agent", "FlareBelt")
                try {
                    if (c.responseCode == 200) c.inputStream.use { i -> File(dir, "$name.tmp").outputStream().use { i.copyTo(it) } }
                } finally { c.disconnect() }
                File(dir, "$name.tmp").takeIf { it.length() > 0 }?.renameTo(f)
            }
        }
        val src = runCatching { BitmapFactory.decodeFile(f.path) }.getOrNull() ?: return null
        val w = 120; val h = 180
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val scaled = Bitmap.createScaledBitmap(src, w, h, true)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        Canvas(out).drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), 14f, 14f, p)
        return out
    }

    const val KIND = "kind"
    const val OPEN = "open"
    const val MARK = "mark"
    const val ROW = "row"
}

/** Abrir la ficha desde un widget (lo atiende la interfaz del teléfono). */
object WidgetNav {
    const val EXTRA = "widget"
    const val LOGIN = "login"
    var pending by mutableStateOf<String?>(null)
    fun take(i: Intent?) {
        i?.getStringExtra(EXTRA)?.let { pending = it; i.removeExtra(EXTRA) }
    }
}

abstract class BoardWidget(private val kind: Board.Kind) : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) {
        Widgets.ensure(ctx)
        ids.forEach { Widgets.draw(ctx, m, it, kind) }
        m.notifyAppWidgetViewDataChanged(ids, R.id.wList)
        // Cada tanto, con la app cerrada: lo liviano de Simkl (solo baja si algo cambió) y Próximamente.
        Simkl.syncSoon()
        if (kind == Board.Kind.SOON) CoroutineScope(Dispatchers.IO).launch { runCatching { SoonRepo.refresh() } }
    }
}

class NextWidget : BoardWidget(Board.Kind.NEXT)
class SoonWidget : BoardWidget(Board.Kind.SOON)
class MoviesWidget : BoardWidget(Board.Kind.MOVIES)
class ComingWidget : BoardWidget(Board.Kind.COMING)

class BoardService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        BoardFactory(applicationContext, Board.Kind.valueOf(intent.getStringExtra(Widgets.KIND) ?: Board.Kind.NEXT.name))
}

private class BoardFactory(private val ctx: Context, private val kind: Board.Kind) : RemoteViewsService.RemoteViewsFactory {
    private var rows: List<Board.Row> = emptyList()
    private val pics = HashMap<String, Bitmap?>()

    override fun onCreate() {}
    override fun onDestroy() {}
    override fun getCount() = rows.size
    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount() = 1
    override fun getItemId(position: Int) = rows.getOrNull(position)?.id?.hashCode()?.toLong() ?: position.toLong()
    override fun hasStableIds() = true

    override fun onDataSetChanged() {
        Widgets.ensure(ctx)
        rows = runCatching { runBlocking { Board.rows(ctx, kind) } }.getOrDefault(emptyList()).take(30)
        val keep = rows.map { it.poster }.toSet()
        pics.keys.retainAll(keep)
        for (u in keep) if (u !in pics) pics[u] = Widgets.poster(ctx, u)
    }

    override fun getViewAt(position: Int): RemoteViews {
        val r = rows.getOrNull(position) ?: return RemoteViews(ctx.packageName, R.layout.widget_row)
        val v = RemoteViews(ctx.packageName, R.layout.widget_row)
        v.setTextViewText(R.id.rTitle, r.title)
        v.setTextViewText(R.id.rSub, r.sub)
        v.setTextViewText(R.id.rRight, r.right)
        v.setViewVisibility(R.id.rRight, if (r.right.isBlank()) View.GONE else View.VISIBLE)
        val pic = pics[r.poster]
        if (pic != null) v.setImageViewBitmap(R.id.rPoster, pic) else v.setImageViewResource(R.id.rPoster, R.drawable.widget_poster_empty)
        v.setOnClickFillInIntent(R.id.rOpen, Intent().putExtra(Widgets.OPEN, r.open))
        if (r.mark != null) {
            v.setViewVisibility(R.id.rCheck, View.VISIBLE)
            v.setOnClickFillInIntent(R.id.rCheck, Intent().putExtra(Widgets.MARK, r.mark).putExtra(Widgets.ROW, r.id))
        } else v.setViewVisibility(R.id.rCheck, View.GONE)
        return v
    }
}

/**
 * Lo que se toca en un renglón del widget llega acá (sin pantalla): abre la ficha o el link, o marca vista.
 * Es una actividad (no un receptor) para que Android siempre deje abrir la app.
 */
class WidgetActivity : Activity() {
    override fun attachBaseContext(base: android.content.Context) { super.attachBaseContext(app.flarebelt.Lang.wrap(base)) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val kind = runCatching { Board.Kind.valueOf(intent.getStringExtra(Widgets.KIND) ?: "") }.getOrNull()
        val mark = intent.getStringExtra(Widgets.MARK)
        val open = intent.getStringExtra(Widgets.OPEN)
        when {
            mark != null && kind != null -> Widgets.mark(this, kind, intent.getStringExtra(Widgets.ROW).orEmpty(), mark)
            open != null && open.startsWith("http") -> runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(open))) }
            open != null && open.isNotBlank() -> startActivity(
                Intent(this, MainActivity::class.java).putExtra(WidgetNav.EXTRA, open)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            )
            else -> startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        finish()
    }
}
