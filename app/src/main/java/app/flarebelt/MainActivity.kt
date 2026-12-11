package app.flarebelt

import android.app.UiModeManager
import android.content.res.Configuration
import android.content.Context
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import app.flarebelt.bg.Background
import app.flarebelt.play.Player
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalContext
import app.flarebelt.data.PcRow
import app.flarebelt.data.SourceRow
import app.flarebelt.scan.Volumes
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import app.flarebelt.ui.fadeEdges
import app.flarebelt.ui.fillFocus
import app.flarebelt.ui.spaceBackground
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.activity.compose.BackHandler
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.flarebelt.ui.Fb
import app.flarebelt.ui.FlareTheme
import app.flarebelt.ui.Logo
import app.flarebelt.ui.LibView
import app.flarebelt.ui.SizePref
import app.flarebelt.ui.Sized
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import app.flarebelt.ui.CrashDialog
import app.flarebelt.diag.Crash
import app.flarebelt.ui.MissingDialog
import app.flarebelt.ui.Section
import app.flarebelt.ui.sectionItems
import app.flarebelt.scan.Library
import app.flarebelt.scan.Lib
import app.flarebelt.scan.buildLib
import app.flarebelt.ui.LevelScreen
import app.flarebelt.ui.Nav
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.transform
import app.flarebelt.ui.focusRing
import app.flarebelt.ui.FocusKeep
import app.flarebelt.update.UpdateDialog
import app.flarebelt.update.UpdateState
import app.flarebelt.update.Updater

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(base: android.content.Context) { super.attachBaseContext(app.flarebelt.Lang.wrap(base)) }

    private val update = UpdateState()
    private var simklLoop: kotlinx.coroutines.Job? = null

    /** Vuelve del reproductor con hasta dónde se vio (docs/REQUISITOS.md §10). */
    private val playLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { Player.onResult(it.data) }

    /** Cartel de Android para borrar un archivo de la tele o un USB (beta 23). */
    private var deleteDone: ((Boolean) -> Unit)? = null
    private val deleteLauncher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        deleteDone?.invoke(it.resultCode == RESULT_OK); deleteDone = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app.flarebelt.scan.Backup.applyPending(applicationContext) // beta 61: antes de tocar ajustes o índice
        Crash.install(this)
        val tv = app.flarebelt.ui.UiModePref.isTv(this, isTv())
        if (!tv) enableEdgeToEdge()
        // Beta 95 (Ber): con la interfaz de TV forzada en un celu, siempre acostado (las dos horizontales).
        requestedOrientation = if (tv && !isTv()) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        Updater.cleanup(this)
        Library.init(this)
        Player.init(this)
        Player.launch = { playLauncher.launch(it) }
        app.flarebelt.simkl.Simkl.init(this)
        app.flarebelt.scan.SoonRepo.init(this)
        app.flarebelt.scan.SagaRepo.init(this)
        app.flarebelt.scan.GenreRepo.init(this)
        app.flarebelt.scan.SuggestRepo.init(this)
        app.flarebelt.scan.Remover.systemAsk = { sender, done ->
            deleteDone = done
            deleteLauncher.launch(androidx.activity.result.IntentSenderRequest.Builder(sender).build())
        }
        Background.schedule(this)
        askNotifications()
        SizePref.load(this)
        app.flarebelt.ui.ViewPrefs.load(this)
        app.flarebelt.ui.SubsPref.load(this)
        app.flarebelt.ui.HeroPref.load(this)
        app.flarebelt.ui.RankPrefs.load(this)
        app.flarebelt.widget.WidgetNav.take(intent)
        // Beta 99: animación de inicio solo al abrir la app desde cero (no al rearmar la pantalla).
        if (savedInstanceState == null && !app.flarebelt.ui.IntroPref.shown && app.flarebelt.ui.IntroPref.on(this)) {
            app.flarebelt.ui.IntroPref.playing = true
        }
        app.flarebelt.ui.IntroPref.shown = true
        setContent {
            FlareTheme {
                Sized(tv) {
                    val lib = rememberLib()
                    // Sagas (beta 35): carátula y cuántas pelis tiene cada una, para las que hay en el disco.
                    LaunchedEffect(lib.lib) { app.flarebelt.scan.SagaRepo.fill(app.flarebelt.scan.sagas(lib.lib.movies).map { it.id }); app.flarebelt.scan.SagaRepo.fillUniverses(); app.flarebelt.scan.GenreRepo.fill(lib.lib.movies.map { it.tmdbId }, lib.lib.shows.map { it.tmdbId }) }
                    if (tv) TvRoot(update, lib) else PhoneRoot(update, lib)
                    UpdateDialog(update)
                    if (!update.showDialog) app.flarebelt.ui.PausedDialog()
                    if (!update.showDialog) Library.asks.firstOrNull()?.let { MissingDialog(it) }
                    CrashDialog()
                    Player.picking?.let { PickPlayer(it) }
                    Player.notice?.let { msg ->
                        AlertDialog(
                            onDismissRequest = { Player.notice = null; Player.offerJust = false }, containerColor = Fb.Superficie,
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Text(msg, color = Fb.Texto)
                                    if (Player.offerJust) app.flarebelt.update.JustInstallButton()
                                }
                            },
                            confirmButton = { TextButton(onClick = { Player.notice = null; Player.offerJust = false }, modifier = Modifier.focusRing()) { Text(t(R.string.got_it)) } },
                        )
                    }
                    app.flarebelt.ui.BackupOfferDialog()
                    app.flarebelt.ui.AvisoHost()
                }
                // Encima de todo, fuera de Sized: a pantalla completa.
                app.flarebelt.ui.IntroOverlay()
            }
        }
    }

    /** Beta 99: mientras se ve la animación de inicio, cualquier botón del control la saltea (y no llega a la app). */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (app.flarebelt.ui.IntroPref.playing) {
            if (event.action == android.view.KeyEvent.ACTION_UP) app.flarebelt.ui.IntroPref.playing = false
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    /** Cada vez que se entra: busca betas nuevas y escanea (docs/REQUISITOS.md §2 y §11). */
    override fun onStart() {
        super.onStart()
        lifecycleScope.launch { update.checkOnStart() }
        // Beta 107: primero se fija si volvieron las fuentes desconectadas (la PC pudo prenderse), después escanea.
        lifecycleScope.launch { Library.recheck(); Library.autoScan() }
        // Beta 111: USB, disco o tarjeta SD nuevos (aviso en Inicio).
        app.flarebelt.ui.NewVolumes.watch(this)
        lifecycleScope.launch { Library.fillCollections() }
        // Beta 133: filas de la pantalla de inicio de la tele (las que no son la principal se ofrecen una vez).
        app.flarebelt.widget.HomeChannels.askBrowsable(this)
        app.flarebelt.widget.HomeChannels.updateAll(this)
        // 2026-12-10: si cambió el idioma, los textos de TMDb se vuelven a pedir en el nuevo.
        Library.relang()
        // Simkl (beta 30): al entrar y, mientras la app está a la vista, cada tanto (beta 31: lo elige el usuario).
        simklLoop?.cancel()
        simklLoop = lifecycleScope.launch {
            while (true) {
                app.flarebelt.simkl.Simkl.syncSoon()
                delay(app.flarebelt.simkl.Simkl.every.coerceIn(10, 60) * 60_000L)
            }
        }
    }

    override fun onStop() {
        app.flarebelt.ui.NewVolumes.unwatch(this)
        simklLoop?.cancel(); simklLoop = null
        // Widgets del teléfono (beta 86): al salir quedan con lo último (pelis nuevas, lo marcado).
        app.flarebelt.widget.Widgets.updateAll(this)
        super.onStop()
    }

    /** Beta 86: tocaron algo en un widget con la app ya abierta. */
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        app.flarebelt.widget.WidgetNav.take(intent)
    }

    /** Android 13+: el aviso de "indexando" necesita permiso. Se pide una sola vez. */
    private fun askNotifications() {
        if (Build.VERSION.SDK_INT < 33) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        val prefs = getSharedPreferences("ajustes", MODE_PRIVATE)
        if (prefs.getBoolean("pidioAvisos", false)) return
        prefs.edit().putBoolean("pidioAvisos", true).apply()
        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 33)
    }

    private fun isTv(): Boolean {
        val ui = getSystemService(UiModeManager::class.java)
        return ui?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
            packageManager.hasSystemFeature("android.software.leanback")
    }
}

/** Fuentes y archivos del índice, armados fuera del hilo de la pantalla. */
@Composable
private fun rememberLib(): LibView {
    val ctx = LocalContext.current.applicationContext
    // Beta 29: antes cada cambio del índice cancelaba el armado anterior; indexando, los cambios llegan sin parar
    // y la biblioteca nunca terminaba de armarse (Pelis y Series vacías). Ahora el armado que empezó termina siempre,
    // los cambios que llegan mientras tanto se juntan en uno solo, y como mucho se rearma dos veces por segundo.
    val flow = remember {
        val d = Library.dao
        val a = combine(d.sources(), d.files(), d.pcs(), d.matches(), d.titles()) { s, f, p, m, t -> Raw(s, f, p, m, t) }
        val b = combine(a, d.watches(), d.techs(), d.episodeInfos(), d.excluded()) { r, w, te, ep, ex -> r.copy(watches = w, techs = te, episodeInfos = ep, excluded = ex) }
        // Beta 61: póster y fondo elegidos a mano.
        combine(b, app.flarebelt.scan.ArtRepo.flow) { r, art ->
            if (art.isEmpty()) r else r.copy(titles = r.titles.map { t ->
                art[t.key]?.let { x -> t.copy(poster = x.poster.ifBlank { t.poster }, backdrop = x.backdrop.ifBlank { t.backdrop }) } ?: t
            })
        }
            .conflate()
            .transform { r ->
                val bases = sourceBases(ctx, r.sources, r.pcs)
                emit(LibView(
                    r.sources,
                    buildLib(r.sources, r.files, r.matches, r.titles, r.watches, r.techs, r.episodeInfos, r.excluded.mapTo(HashSet()) { it.fingerprint }) { bases[it.id].orEmpty() },
                    r.files.groupingBy { it.sourceId }.eachCount(), r.pcs, r.excluded,
                ))
                delay(500)
            }
            .flowOn(Dispatchers.Default)
    }
    val view by flow.collectAsState(initial = LibView(emptyList(), Lib(), emptyMap()))
    return view
}

/** Todo lo que sale del índice, junto, para armar la biblioteca de una sola vez. */
private data class Raw(
    val sources: List<SourceRow>, val files: List<app.flarebelt.data.FileRow>, val pcs: List<PcRow>,
    val matches: List<app.flarebelt.data.MatchRow>, val titles: List<app.flarebelt.data.TitleRow>,
    val watches: List<app.flarebelt.data.WatchRow> = emptyList(), val techs: List<app.flarebelt.data.TechRow> = emptyList(),
    val episodeInfos: List<app.flarebelt.data.EpisodeInfoRow> = emptyList(), val excluded: List<app.flarebelt.data.ExcludedRow> = emptyList(),
)

/**
 * Carpeta raíz completa de cada fuente, para la tercera línea de cada archivo:
 * `//NOMBRE-PC/compartida/carpeta` o la ruta real del volumen (`/storage/…/carpeta`).
 */
private fun sourceBases(ctx: Context, sources: List<SourceRow>, pcs: List<PcRow>): Map<Long, String> {
    val volumes = runCatching { Volumes.list(ctx) }.getOrDefault(emptyList())
    fun clean(p: String) = p.replace('\\', '/').trim('/')
    return sources.associate { s ->
        s.id to if (s.kind == "smb") {
            val pc = pcs.firstOrNull { it.id == s.pcId }?.name?.ifBlank { null } ?: s.host
            listOf(pc, clean(s.share), clean(s.root)).filter { it.isNotEmpty() }.joinToString("/", prefix = "//")
        } else {
            val dir = volumes.firstOrNull { it.id == s.volume }?.dir?.path ?: return@associate s.id to ""
            listOf(dir.trimEnd('/'), clean(s.root)).filter { it.isNotEmpty() }.joinToString("/")
        }
    }
}

/** Ancho del menú lateral cerrado (beta 98): solo los íconos. */
private val MENU_CLOSED = 84.dp

/** Android TV: menú lateral a la izquierda (docs/UI.md), todo navegable con el control. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun TvRoot(update: UpdateState, lib: LibView) {
    var section by rememberSaveable { mutableStateOf(Section.INICIO) }
    // Navegación con el control: ver docs/UI.md, "Navegación con el control".
    // Un "ancla" por ítem del menú (nivel 0), para volver al de la sección actual.
    val menu = remember { Section.entries.associateWith { FocusRequester() } }
    // El contenido (nivel 1 en adelante) recuerda el último elemento con foco; si no hay, el primero.
    val content = remember { FocusRequester() }
    var inContent by remember { mutableStateOf(false) }
    var inMenu by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // Red de seguridad (beta 21): si el contenido pierde el foco y nadie lo tiene (lo enfocado desapareció),
    // se devuelve a lo mismo o a una vecina; si no hay, al contenido. Si el usuario fue al menú, no se toca.
    // Beta 46: ¿fue el usuario al menú (← o Volver)? Si el foco cae en el menú sin eso, fue Android que lo tiró ahí
    // porque lo enfocado desapareció (por ejemplo, al responder en «Por confirmar»): se devuelve al contenido.
    val userToMenu = remember { booleanArrayOf(false) }
    val contentLostAt = remember { longArrayOf(0L) }
    fun rescue(fromMenu: Boolean = false) = scope.launch {
        withFrameNanos { }; withFrameNanos { }
        if (inContent || (inMenu && !fromMenu)) return@launch
        for (r in FocusKeep.candidates()) {
            runCatching { r.requestFocus() }
            withFrameNanos { }
            if (inContent) return@launch
        }
        if (!inContent && !inMenu) runCatching { content.requestFocus() }
    }
    val list = remember(section) { LazyListState() }
    // ¿El foco viene de moverse dentro del menú? Solo así un ítem del menú cambia la sección
    // (si la app manda el foco al menú por su cuenta, no te cambia de sección).
    val movingInMenu = remember { booleanArrayOf(false) }
    LaunchedEffect(Unit) { runCatching { menu.getValue(Section.INICIO).requestFocus() } }
    // Beta 133: una tarjeta de la pantalla de inicio de la tele abre su ficha, con el foco adentro (no en el menú).
    val fromHome = app.flarebelt.widget.WidgetNav.pending
    LaunchedEffect(fromHome) {
        val w = fromHome ?: return@LaunchedEffect
        app.flarebelt.widget.WidgetNav.pending = null
        val l = when {
            w.startsWith("m") -> app.flarebelt.ui.Level.MovieL(w)
            w.startsWith("t") -> app.flarebelt.ui.Level.ShowL(w)
            else -> return@LaunchedEffect
        }
        section = Section.INICIO; Nav.clear(); FocusKeep.forget(); Nav.open(l)
        repeat(8) {
            withFrameNanos { }
            if (inContent) return@LaunchedEffect
            runCatching { content.requestFocus() }
        }
    }
    // Beta 51: si el foco quedó en el menú con una ficha abierta, Volver sube un nivel (antes salía de la app).
    // El nivel que queda arriba se lleva el foco solo (LevelScreen).
    BackHandler(enabled = Nav.stack.isNotEmpty() && !inContent) { Nav.back() }

    // Beta 98 (Ber): el menú queda en una columna de íconos y se despliega, por encima del contenido
    // y sin moverlo, cuando le llega el foco. Beta 99: vuelve la línea curva sutil, que se desliza con el borde.
    val open = inMenu
    val menuWidth by androidx.compose.animation.core.animateDpAsState(if (open) 240.dp else MENU_CLOSED, label = "menu")
    Box(Modifier.fillMaxSize().then(Modifier.spaceBackground())) {
        Column(
            Modifier
                .zIndex(1f)
                .width(menuWidth)
                .fillMaxHeight()
                .drawBehind { app.flarebelt.ui.menuPanel(this, open) }
                .onFocusChanged {
                    val was = inMenu
                    inMenu = it.hasFocus
                    // Llegó al menú sin que el usuario fuera: lo enfocado en el contenido se borró. Se devuelve.
                    if (it.hasFocus && !was && !userToMenu[0] && System.currentTimeMillis() - contentLostAt[0] < 1_000) {
                        movingInMenu[0] = false
                        rescue(fromMenu = true)
                    }
                    if (!it.hasFocus) userToMenu[0] = false
                }
                // Si algún día no entran todos, el menú se desplaza al bajar con el control.
                .verticalScroll(rememberScrollState())
                // A la derecha deja aire para que las pastillas no toquen la línea curva.
                .padding(start = if (open) 14.dp else 10.dp, end = if (open) 34.dp else 18.dp, top = 30.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(Modifier.padding(start = if (open) 14.dp else 0.dp, bottom = 26.dp)) { app.flarebelt.ui.MenuLogo(open) }
            Section.entries.forEach { s ->
                val selected = s == section
                // Beta 85 (Ber): en el menú la elegida sigue siendo la pastilla azul brillante, también con el foco.
                val white = false
                Row(
                    Modifier
                        .fillMaxWidth()
                        .focusRequester(menu.getValue(s))
                        .focusProperties { right = content }
                        .onFocusChanged {
                            if (it.isFocused) {
                                if (movingInMenu[0] && section != s) { section = s; Nav.clear(); FocusKeep.forget() }
                                movingInMenu[0] = true
                            }
                        }
                        .focusRing(RoundedCornerShape(50))
                        // La sección elegida: pastilla azul brillante con reflejo arriba y resplandor.
                        .then(if (white) Modifier.background(Color.White, RoundedCornerShape(50)) else if (selected) Modifier.drawBehind { app.flarebelt.ui.menuPill(this) } else Modifier)
                        .clip(RoundedCornerShape(50))
                        .clickable { section = s; Nav.clear(); FocusKeep.forget() }
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(s.icon, s.label, tint = if (white) app.flarebelt.ui.FocusInk else if (selected) Color.White else Fb.Texto2, modifier = Modifier.size(24.dp))
                    // Cerrado, solo el ícono (el renglón sigue siendo el mismo Row enfocable).
                    if (open) {
                        Spacer(Modifier.width(14.dp))
                        Text(
                            s.label, maxLines = 1,
                            color = if (white) app.flarebelt.ui.FocusInk else if (selected) Color.White else Fb.Texto,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
            if (open) app.flarebelt.ui.MenuLibrary(lib.lib.movies.size, lib.lib.shows.size)
        }
        Box(
            Modifier
                .fillMaxSize()
                .padding(start = MENU_CLOSED)
                .zIndex(0f)
                // Beta 75: lo que se desplaza se funde a negro abajo (y apenas arriba) en vez de cortarse.
                .then(Modifier.fadeEdges())
                .onFocusChanged {
                    val had = inContent
                    inContent = it.hasFocus
                    if (it.hasFocus) { movingInMenu[0] = false; userToMenu[0] = false }
                    else if (had) { contentLostAt[0] = System.currentTimeMillis(); rescue() }
                }
                // Volver: sube un nivel (ficha → lista → menú). En la lista (nivel 1) va al menú, al ítem de esta sección.
                // Con un cartel abierto, Volver lo cierra el cartel.
                .onPreviewKeyEvent { e ->
                    if (e.key != Key.Back || !inContent) return@onPreviewKeyEvent false
                    if (e.type == KeyEventType.KeyUp) {
                        if (!Nav.back()) { userToMenu[0] = true; runCatching { menu.getValue(section).requestFocus() } }
                    }
                    true
                }
                // ← sin nada más a la izquierda: al menú, al ítem de esta sección. ↑ ↓ → en el borde: se queda.
                .focusProperties {
                    exit = { dir -> if (dir == FocusDirection.Left) { userToMenu[0] = true; menu.getValue(section) } else FocusRequester.Cancel }
                }
                .focusRequester(content)
                // Sin "plan B" a un elemento puntual: si no hay a quién volver, entra al primero que exista
                // (apuntar a uno que todavía no se dibujó cerraba la app, beta 8).
                .focusRestorer()
                .focusGroup(),
        ) {
            if (Nav.stack.isEmpty()) {
                // Beta 121: el fondo grande va detrás de la lista y sube con ella.
                val art = if (section in artSections) app.flarebelt.ui.artFor(section, lib.lib) else emptyList()
                val hasHero = section !in artSections && app.flarebelt.ui.heroFor(section, lib.lib).isNotEmpty()
                if (art.isNotEmpty()) app.flarebelt.ui.HeroBackdrop(section.name, "fondo", list, 28.dp)
                else if (hasHero) app.flarebelt.ui.HeroBackdrop(section.name, "destacado", list, 0.dp)
                LazyColumn(
                    state = list,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 36.dp, vertical = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    // En Pelis el título lo pone el destacado (beta 75). Beta 120: Sagas, Empezadas, Próximamente y
                    // Rankings, con un fondo grande al azar detrás del título (sin datos ni botones).
                    if (art.isNotEmpty()) item(key = "fondo") { app.flarebelt.ui.ArtTitle(section.name, section.title, art) }
                    else if (section in artSections || app.flarebelt.ui.heroFor(section, lib.lib).isEmpty())
                        item { Text(section.title, style = MaterialTheme.typography.headlineLarge, color = Fb.Texto) }
                    sectionItems(section, update, lib, compact = false, first = Modifier)
                }
            } else {
                LevelScreen(lib.lib, compact = false)
            }
        }
    }
    // Al volver de una ficha, el foco cae en la carátula que se había abierto (docs/UI.md).
    ReturnFocus(content)
}

/** Cuando se cierra el último nivel, deja el foco en lo que se había elegido (si ya no está, en la lista). */
@Composable
private fun ReturnFocus(content: FocusRequester) {
    val empty = Nav.stack.isEmpty()
    LaunchedEffect(empty) {
        if (!empty || Nav.returnKey == null) return@LaunchedEffect
        withFrameNanos { }; withFrameNanos { }
        if (runCatching { Nav.returnFocus.requestFocus() }.isFailure) runCatching { content.requestFocus() }
    }
}

/** "Preguntar cada vez": la lista de reproductores la arma FlareBelt (Android TV muchas veces no pregunta). */
@Composable
private fun PickPlayer(p: Player.Pick) {
    val first = remember { FocusRequester() }
    LaunchedEffect(p) { withFrameNanos { }; runCatching { first.requestFocus() } }
    AlertDialog(
        onDismissRequest = { Player.picking = null }, containerColor = Fb.Superficie,
        title = { Text(t(R.string.open_with_q)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                p.options.forEachIndexed { i, (pkg, label) ->
                    TextButton(
                        onClick = { Player.pick(pkg) },
                        modifier = (if (i == 0) Modifier.focusRequester(first) else Modifier).fillMaxWidth().focusRing(),
                    ) { Text(if (pkg == Player.JUST) t(R.string.recommended_x, label) else label, modifier = Modifier.fillMaxWidth()) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { Player.picking = null }, modifier = Modifier.focusRing()) { Text(t(R.string.cancel)) } },
    )
}

/**
 * Teléfono (beta 100, diseño C de Ber): arriba el logo (es Inicio), la lupa (Buscar) y los botones Pelis, Series,
 * Empezadas y Próximamente; abajo Inicio, Sagas, Index y Ajustes. El encabezado queda fijo y se funde con un
 * degradado, sin cortes de caja. El fondo de nebulosa va oscurecido al 75 % con azul noche.
 * Atrás cierra la ficha y después vuelve a Inicio.
 */
private val phoneNav = listOf(Section.INICIO, Section.SAGAS, Section.INDEX, Section.AJUSTES)
private val phoneChips = listOf(Section.PELIS, Section.SERIES, Section.EMPEZADAS, Section.PROXIMAMENTE, Section.RANKINGS)

@Composable
private fun PhoneRoot(update: UpdateState, lib: LibView) {
    var section by rememberSaveable { mutableStateOf(Section.INICIO) }
    val list = remember(section) { LazyListState() }
    val density = androidx.compose.ui.platform.LocalDensity.current
    var headerH by remember { mutableStateOf(0.dp) }
    val navColors = NavigationBarItemDefaults.colors(
        selectedIconColor = Fb.AcentoSuave, selectedTextColor = Fb.Texto,
        indicatorColor = Fb.AcentoSuaveFondo,
        unselectedIconColor = Fb.Texto2, unselectedTextColor = Fb.Texto2,
    )
    Scaffold(
        modifier = Modifier.spaceBackground(veil = 0.75f),
        containerColor = Color.Transparent,
        bottomBar = {
            NavigationBar(containerColor = Fb.Menu) {
                phoneNav.forEach { s ->
                    NavigationBarItem(
                        // Inicio queda marcado también en las secciones de arriba (Pelis, Series, Buscar...).
                        selected = if (s == Section.INICIO) section !in phoneNav || section == Section.INICIO else s == section,
                        onClick = { section = s; Nav.clear() },
                        icon = { Icon(s.icon, null) },
                        label = { Text(s.label, maxLines = 1) },
                        colors = navColors,
                    )
                }
            }
        },
    ) { pad ->
        // Beta 86: lo que se tocó en un widget (ficha o conectar con Simkl).
        val fromWidget = app.flarebelt.widget.WidgetNav.pending
        LaunchedEffect(fromWidget) {
            val w = fromWidget ?: return@LaunchedEffect
            app.flarebelt.widget.WidgetNav.pending = null
            when {
                w == app.flarebelt.widget.WidgetNav.LOGIN -> {
                    Nav.clear(); section = Section.AJUSTES
                    if (!app.flarebelt.simkl.Simkl.connected) app.flarebelt.simkl.Simkl.startLogin()
                }
                w.startsWith("m") -> { Nav.clear(); Nav.open(app.flarebelt.ui.Level.MovieL(w)) }
                w.startsWith("t") -> { Nav.clear(); Nav.open(app.flarebelt.ui.Level.ShowL(w)) }
            }
        }
        BackHandler(enabled = Nav.stack.isNotEmpty() || section != Section.INICIO) {
            if (Nav.stack.isNotEmpty()) Nav.back() else section = Section.INICIO
        }
        val top = pad.calculateTopPadding()
        Box(Modifier.fillMaxSize().padding(bottom = pad.calculateBottomPadding())) {
            if (Nav.stack.isEmpty()) {
                LazyColumn(
                    state = list,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp, top = top + headerH + 20.dp), // Beta 103: más aire bajo los botones
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (section in phoneNav && section != Section.INICIO) item {
                        Text(section.label, style = MaterialTheme.typography.headlineLarge, color = Fb.Texto)
                    }
                    sectionItems(section, update, lib, compact = true, first = Modifier)
                }
                PhoneHeader(
                    section = section,
                    onSection = { section = it; Nav.clear() },
                    modifier = Modifier.fillMaxWidth()
                        .onSizeChanged { headerH = with(density) { it.height.toDp() } - top - 22.dp }
                        .drawBehind {
                            // Degradado, no franja: oscuro arriba y se desvanece hacia el contenido.
                            // Beta 103 (Ber): opaco hasta los botones, así no se empasta lo que pasa por abajo;
                            // se funde recién en los últimos 22 dp.
                            val fade = ((size.height - 22.dp.toPx()) / size.height).coerceIn(0f, 1f)
                            drawRect(
                                androidx.compose.ui.graphics.Brush.verticalGradient(
                                    0f to Color(0xFF020612), fade to Color(0xFF020612), 1f to Color.Transparent,
                                ),
                            )
                        }
                        .padding(top = top),
                )
            } else {
                Box(Modifier.fillMaxSize().padding(top = top)) { LevelScreen(lib.lib, compact = true) }
            }
        }
    }
}

/** Encabezado fijo del teléfono: logo (Inicio), lupa (Buscar) y los cuatro botones (beta 101: vuelven al tamaño de la primera maqueta; al 75 % quedaban muy chicos). */
@Composable
private fun PhoneHeader(section: Section, onSection: (Section) -> Unit, modifier: Modifier) {
    Column(modifier.padding(start = 14.dp, end = 12.dp, top = 6.dp, bottom = 22.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.clip(RoundedCornerShape(10.dp)).focusRing(RoundedCornerShape(10.dp))
                    .clickable { onSection(Section.INICIO) }.padding(vertical = 2.dp, horizontal = 2.dp),
            ) {
                // Beta 101: como el banner de Ber: diafragma con el destello entero, FLAREBELT y la bajada.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.foundation.Image(
                        androidx.compose.ui.res.painterResource(R.drawable.diafragma_flare), null,
                        Modifier.height(46.dp).offset(x = (-10).dp),
                    )
                    Column(Modifier.offset(x = (-14).dp)) {
                        Logo(22)
                        Text(
                            "MOVIES · SERIES · EPISODES", fontFamily = app.flarebelt.ui.Exo, fontSize = 7.6.sp,
                            letterSpacing = 1.6.sp, color = Color(0xFFD6DDE8), maxLines = 1,
                            modifier = Modifier.padding(start = 2.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            val buscando = section == Section.BUSCAR
            Box(
                Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape)
                    .focusRing(androidx.compose.foundation.shape.CircleShape)
                    .background(if (buscando) Fb.Acento else Color(0x66000000))
                    .border(1.dp, if (buscando) Fb.Acento else Color(0x26FFFFFF), androidx.compose.foundation.shape.CircleShape)
                    .clickable { onSection(Section.BUSCAR) },
                contentAlignment = Alignment.Center,
            ) { Icon(Section.BUSCAR.icon, t(R.string.search), tint = if (buscando) Color(0xFF00131F) else Color.White, modifier = Modifier.size(22.dp)) }
        }
        Row(
            Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            phoneChips.forEach { s ->
                val on = s == section
                val shape = RoundedCornerShape(16.dp)
                Text(
                    s.label,
                    color = if (on) Color(0xFF00131F) else Fb.Texto,
                    fontSize = 12.5.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    modifier = Modifier.clip(shape).focusRing(shape)
                        .background(if (on) Fb.Acento else Color(0x59000000))
                        .border(1.dp, if (on) Fb.Acento else Color(0x30FFFFFF), shape)
                        .clickable { onSection(s) }
                        .padding(horizontal = 11.dp, vertical = 5.dp),
                )
            }
        }
    }
}


/** Beta 120: pantallas de la tele con fondo grande al azar en vez de destacado. */
private val artSections = setOf(app.flarebelt.ui.Section.SAGAS, app.flarebelt.ui.Section.EMPEZADAS, app.flarebelt.ui.Section.PROXIMAMENTE, app.flarebelt.ui.Section.RANKINGS, app.flarebelt.ui.Section.BUSCAR)
