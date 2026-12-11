package app.flarebelt.widget

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.tvprovider.media.tv.PreviewChannel
import androidx.tvprovider.media.tv.PreviewChannelHelper
import androidx.tvprovider.media.tv.PreviewProgram
import androidx.tvprovider.media.tv.TvContractCompat
import androidx.tvprovider.media.tv.WatchNextProgram
import app.flarebelt.MainActivity
import app.flarebelt.R
import app.flarebelt.scan.ArtRepo
import app.flarebelt.scan.Library
import app.flarebelt.t
import app.flarebelt.tmdb.Tmdb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Beta 133: filas de FlareBelt en la pantalla de inicio de Android TV (como NOVA, YouTube o SmartTube).
 * - «FlareBelt»: lo empezado y el próximo capítulo de cada serie (la fila principal, aparece sola).
 * - «Películas sin ver» y «Próximos episodios»: la tele pregunta una vez si se agregan.
 * - Lo empezado también va a «Seguir viendo» de Google TV.
 * Cada tarjeta abre su ficha. Se arma con lo mismo que los widgets (Board) y se actualiza junto con ellos.
 */
object HomeChannels {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var job: Job? = null
    private const val MAX = 20

    private enum class Ch(val id: String) { MAIN("flarebelt"), MOVIES("pelis"), SOON("proximos") }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("inicio", Context.MODE_PRIVATE)

    fun supported(ctx: Context) =
        Build.VERSION.SDK_INT >= 26 && ctx.packageManager.hasSystemFeature("android.software.leanback")

    /** Vuelve a armar las filas (los pedidos seguidos se juntan en uno). */
    fun updateAll(ctx: Context) {
        val app = ctx.applicationContext
        if (!supported(app)) return
        job?.cancel()
        job = scope.launch {
            delay(1500)
            runCatching { Widgets.ensure(app); sync(app) }
        }
    }

    /** Una tarjeta: clave de la ficha, título, línea de abajo, imagen y, si está empezada, por dónde va. */
    private data class Card(
        val key: String, val title: String, val sub: String, val image: String, val wide: Boolean,
        val episode: Boolean = false, val position: Long = 0, val duration: Long = 0, val at: Long = 0,
    )

    private suspend fun sync(ctx: Context) {
        val dao = Library.dao
        val titles = dao.titlesNow().associateBy { it.key }
        val art = ArtRepo.flow.value
        fun backdrop(key: String) = (art[key]?.backdrop?.ifBlank { null } ?: titles[key]?.backdrop).orEmpty()
            .let { if (it.isBlank()) "" else Tmdb.poster(it, 780) }
        fun poster(key: String) = (art[key]?.poster?.ifBlank { null } ?: titles[key]?.poster).orEmpty()
            .let { if (it.isBlank()) "" else Tmdb.poster(it, 342) }

        // Lo empezado (no visto, con posición), lo último primero.
        val started = dao.watchesNow().filter { it.started }.sortedByDescending { it.lastPlayed }.mapNotNull { w ->
            val parts = w.key.split(':')
            val t = titles[parts[0]] ?: return@mapNotNull null
            val ep = parts.size == 3
            val sub = if (ep) "T%02d E%02d".format(parts[1].toIntOrNull() ?: 0, parts[2].toIntOrNull() ?: 0) else t.releaseDate.take(4)
            Card(t.key, t.title, sub, backdrop(t.key).ifBlank { poster(t.key) }, wide = true,
                episode = ep, position = w.position, duration = w.duration, at = w.lastPlayed)
        }
        // El próximo capítulo de cada serie (Simkl), solo lo que está en la biblioteca.
        val next = runCatching { Board.rows(ctx, Board.Kind.NEXT) }.getOrDefault(emptyList())
            .filter { it.open in titles }
            .map { Card(it.open, it.title, it.sub, backdrop(it.open).ifBlank { poster(it.open) }, wide = true) }
        val main = (started + next.filter { n -> started.none { it.key == n.key } }).distinctBy { it.key }.take(MAX)

        val movies = runCatching { Board.rows(ctx, Board.Kind.MOVIES) }.getOrDefault(emptyList())
            .filter { it.open in titles }.take(MAX)
            .map { Card(it.open, it.title, it.sub, poster(it.open), wide = false) }
        val soon = runCatching { Board.rows(ctx, Board.Kind.SOON) }.getOrDefault(emptyList())
            .filter { it.open in titles }.take(MAX)
            .map { Card(it.open, it.title, listOf(it.sub, it.right).filter { s -> s.isNotBlank() }.joinToString(" · "), poster(it.open), wide = false) }

        val helper = PreviewChannelHelper(ctx)
        publish(ctx, helper, Ch.MAIN, "FlareBelt", main)
        publish(ctx, helper, Ch.MOVIES, t(R.string.w_movies), movies)
        publish(ctx, helper, Ch.SOON, t(R.string.w_soon), soon)
        watchNext(ctx, started.take(MAX))
    }

    /** Para que cada tarjeta abra su ficha (lo atiende MainActivity, igual que los widgets). */
    private fun open(ctx: Context, key: String): Uri = Uri.parse(
        Intent(ctx, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .setData(Uri.parse("flarebelt://ficha/$key"))
            .putExtra(WidgetNav.EXTRA, key)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .toUri(Intent.URI_INTENT_SCHEME),
    )

    private fun appLink(ctx: Context): Uri = Uri.parse(
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).toUri(Intent.URI_INTENT_SCHEME),
    )

    @SuppressLint("RestrictedApi")
    private fun publish(ctx: Context, helper: PreviewChannelHelper, ch: Ch, name: String, cards: List<Card>) {
        val existing = runCatching { helper.allChannels }.getOrDefault(emptyList()).firstOrNull { it.internalProviderId == ch.id }
        val channelId = if (existing == null) {
            if (cards.isEmpty()) return
            val logo = BitmapFactory.decodeResource(ctx.resources, R.drawable.diafragma_flare)
            val id = helper.publishChannel(
                PreviewChannel.Builder()
                    .setDisplayName(name)
                    .setAppLinkIntentUri(appLink(ctx))
                    .setLogo(logo)
                    .setInternalProviderId(ch.id)
                    .build(),
            )
            // La fila principal aparece sola; las otras se ofrecen una vez desde la app (askBrowsable).
            if (ch == Ch.MAIN) runCatching { TvContractCompat.requestChannelBrowsable(ctx, id) }
            id
        } else {
            if (existing.displayName?.toString() != name) runCatching {
                helper.updatePreviewChannel(existing.id, PreviewChannel.Builder(existing).setDisplayName(name).build())
            }
            existing.id
        }
        prefs(ctx).edit().putLong(ch.id, channelId).apply()

        // Se reemplazan las tarjetas (son pocas): lo que ya no va se borra.
        val old = ArrayList<Long>()
        runCatching {
            ctx.contentResolver.query(
                TvContractCompat.buildPreviewProgramsUriForChannel(channelId),
                arrayOf(TvContractCompat.PreviewPrograms._ID), null, null, null,
            )?.use { c -> while (c.moveToNext()) old += c.getLong(0) }
        }
        old.forEach { runCatching { helper.deletePreviewProgram(it) } }
        cards.forEachIndexed { i, c ->
            runCatching {
                helper.publishPreviewProgram(
                    PreviewProgram.Builder()
                        .setChannelId(channelId)
                        .setType(if (c.key.startsWith("m")) TvContractCompat.PreviewPrograms.TYPE_MOVIE else TvContractCompat.PreviewPrograms.TYPE_TV_SERIES)
                        .setTitle(c.title)
                        .setDescription(c.sub)
                        .setPosterArtUri(Uri.parse(c.image))
                        .setPosterArtAspectRatio(if (c.wide) TvContractCompat.PreviewPrograms.ASPECT_RATIO_16_9 else TvContractCompat.PreviewPrograms.ASPECT_RATIO_2_3)
                        .setIntentUri(open(ctx, c.key))
                        .setInternalProviderId(c.key)
                        .setWeight(cards.size - i)
                        .apply {
                            if (c.duration > 0) {
                                setDurationMillis(c.duration.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                                setLastPlaybackPositionMillis(c.position.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                            }
                        }
                        .build(),
                )
            }
        }
    }

    /** «Seguir viendo» de Google TV: lo empezado. Lo que el usuario sacó de ahí no se vuelve a poner. */
    @SuppressLint("RestrictedApi")
    private fun watchNext(ctx: Context, cards: List<Card>) {
        val cr = ctx.contentResolver
        val mine = HashMap<String, WatchNextProgram>()
        runCatching {
            cr.query(TvContractCompat.WatchNextPrograms.CONTENT_URI, WatchNextProgram.PROJECTION, null, null, null)?.use { c ->
                while (c.moveToNext()) WatchNextProgram.fromCursor(c).let { p -> p.internalProviderId?.let { mine[it] = p } }
            }
        }
        val want = cards.associateBy { it.key }
        for ((key, p) in mine) if (key !in want) runCatching { cr.delete(TvContractCompat.buildWatchNextProgramUri(p.id), null, null) }
        for (c in cards) runCatching {
            val old = mine[c.key]
            if (old != null && !old.isBrowsable) return@runCatching
            val b = (if (old != null) WatchNextProgram.Builder(old) else WatchNextProgram.Builder())
                .setType(if (c.episode) TvContractCompat.WatchNextPrograms.TYPE_TV_EPISODE else TvContractCompat.WatchNextPrograms.TYPE_MOVIE)
                .setWatchNextType(TvContractCompat.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE)
                .setLastEngagementTimeUtcMillis(c.at)
                .setTitle(c.title)
                .setDescription(c.sub)
                .setPosterArtUri(Uri.parse(c.image))
                .setPosterArtAspectRatio(TvContractCompat.WatchNextPrograms.ASPECT_RATIO_16_9)
                .setIntentUri(open(ctx, c.key))
                .setInternalProviderId(c.key)
                .apply {
                    if (c.duration > 0) {
                        setDurationMillis(c.duration.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                        setLastPlaybackPositionMillis(c.position.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                    }
                }
            if (old != null) cr.update(TvContractCompat.buildWatchNextProgramUri(old.id), b.build().toContentValues(), null, null)
            else cr.insert(TvContractCompat.WatchNextPrograms.CONTENT_URI, b.build().toContentValues())
        }
    }

    /**
     * Las filas que no son la principal: Android pide permiso con un cartel. Se pregunta una sola vez por fila,
     * de a una por vez y con la app abierta (si no, Android no muestra el cartel).
     */
    fun askBrowsable(a: Activity) {
        if (!supported(a)) return
        val p = prefs(a)
        for (ch in listOf(Ch.MOVIES, Ch.SOON)) {
            val id = p.getLong(ch.id, -1)
            if (id < 0 || p.getBoolean("asked_" + ch.id, false)) continue
            p.edit().putBoolean("asked_" + ch.id, true).apply()
            runCatching {
                @Suppress("DEPRECATION")
                a.startActivityForResult(
                    Intent(TvContractCompat.ACTION_REQUEST_CHANNEL_BROWSABLE).putExtra(TvContractCompat.EXTRA_CHANNEL_ID, id),
                    0x7C,
                )
            }
            return
        }
    }
}
