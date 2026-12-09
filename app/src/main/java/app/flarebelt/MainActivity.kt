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
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.zIndex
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
import app.flarebelt.ui.HomeBackdrop
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.rememberLazyListState
import app.flarebelt.ui.SizePref
import app.flarebelt.ui.UiMode
import app.flarebelt.ui.UiModePref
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
        val deviceIsTv = isTv()
        UiModePref.load(this)
        if (!deviceIsTv) enableEdgeToEdge()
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
        app.flarebelt.widget.WidgetNav.take(intent)
        setContent {
            val mode = UiModePref.current
            val tv = when (mode) {
                UiMode.AUTO -> deviceIsTv
                UiMode.PHONE -> false
                UiMode.TV -> true
            }
            LaunchedEffect(mode) {
                if (!deviceIsTv) requestedOrientation = if (mode == UiMode.TV)
                    android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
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
                            confirmButton = { TextButton(onClick = { Player.notice = null; Player.offerJust = false }, modifier = Modifier.focusRing()) { Text("Entendido") } },
                        )
                    }
                    app.flarebelt.ui.BackupOfferDialog()
                    app.flarebelt.ui.AvisoHost()
                }
            }
        }
    }

    /** Cada vez que se entra: busca betas nuevas y escanea (docs/REQUISITOS.md §2 y §11). */
    override fun onStart() {
        super.onStart()
        lifecycleScope.launch { update.checkOnStart() }
        lifecycleScope.launch { Library.autoScan() }
        lifecycleScope.launch { Library.fillCollections() }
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
    val continueScroll = rememberLazyListState()
    var homeBackdrop by remember(section) { mutableStateOf("") }
    // ¿El foco viene de moverse dentro del menú? Solo así un ítem del menú cambia la sección
    // (si la app manda el foco al menú por su cuenta, no te cambia de sección).
    val movingInMenu = remember { booleanArrayOf(false) }
    val railWidth = 76.dp
    val menuWidth by animateDpAsState(
        if (inMenu) 224.dp else railWidth, tween(180), label = "menú lateral",
    )
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { content.requestFocus() }
        withFrameNanos { }
        if (!inContent && !inMenu) runCatching { menu.getValue(Section.INICIO).requestFocus() }
    }
    // Beta 51: si el foco quedó en el menú con una ficha abierta, Volver sube un nivel (antes salía de la app).
    // El nivel que queda arriba se lleva el foco solo (LevelScreen).
    BackHandler(enabled = Nav.stack.isNotEmpty() && !inContent) { Nav.back() }

    Box(Modifier.fillMaxSize().then(Modifier.spaceBackground())) {
        Column(
            Modifier
                .zIndex(1f)
                .width(menuWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(topEnd = 18.dp, bottomEnd = 18.dp))
                .background(Fb.Menu.copy(alpha = 0.98f))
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
                .padding(horizontal = 10.dp, vertical = 20.dp)
                .focusGroup(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(Modifier.padding(start = 5.dp, bottom = 12.dp)) {
                app.flarebelt.ui.MenuLogo(showName = inMenu)
            }
            Section.entries.forEach { s ->
                val selected = s == section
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
                        .then(if (selected) Modifier.drawBehind { app.flarebelt.ui.menuPill(this) } else Modifier)
                        .clip(RoundedCornerShape(50))
                        .clickable { section = s; Nav.clear(); FocusKeep.forget() }
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        s.icon, contentDescription = if (inMenu) null else s.label,
                        tint = if (selected) Color.White else Fb.Texto2, modifier = Modifier.size(24.dp),
                    )
                    if (inMenu) {
                        Spacer(Modifier.width(14.dp))
                        Text(
                            s.label, color = if (selected) Color.White else Fb.Texto,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1, overflow = TextOverflow.Clip,
                        )
                    }
                }
            }
            if (inMenu) app.flarebelt.ui.MenuLibrary(lib.lib.movies.size, lib.lib.shows.size)
        }
        Box(
            Modifier
                .fillMaxSize()
                .padding(start = railWidth)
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
                if (section == Section.INICIO) {
                    val defaultBackdrop = lib.lib.movies.maxByOrNull { it.addedAt }?.backdrop.orEmpty()
                        .ifBlank { lib.lib.shows.maxByOrNull { it.addedAt }?.backdrop.orEmpty() }
                    HomeBackdrop(
                        if (inContent) homeBackdrop.ifBlank { defaultBackdrop } else defaultBackdrop,
                        Modifier.align(Alignment.TopEnd).fillMaxWidth(0.82f).aspectRatio(16f / 9f),
                    )
                }
                LazyColumn(
                    state = list,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 36.dp, vertical = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    // En Pelis el título lo pone el destacado (beta 75).
                    if (section != Section.INICIO && app.flarebelt.ui.heroFor(section, lib.lib).isEmpty())
                        item { Text(section.label, style = MaterialTheme.typography.headlineLarge, color = Fb.Texto) }
                    sectionItems(
                        section, update, lib, compact = false, first = Modifier,
                        continueScroll = continueScroll, onHomeBackdrop = { homeBackdrop = it },
                    )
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
        title = { Text("¿Con cuál lo abro?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                p.options.forEachIndexed { i, (pkg, label) ->
                    TextButton(
                        onClick = { Player.pick(pkg) },
                        modifier = (if (i == 0) Modifier.focusRequester(first) else Modifier).fillMaxWidth().focusRing(),
                    ) { Text(if (pkg == Player.JUST) "$label (recomendado)" else label, modifier = Modifier.fillMaxWidth()) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { Player.picking = null }, modifier = Modifier.focusRing()) { Text("Cancelar") } },
    )
}

/**
 * Teléfono (beta 61): abajo Inicio, Pelis, Series, Buscar y «Más» (Sagas, Empezadas, Próximamente, Index y Ajustes,
 * en tarjetas grandes para el dedo). Atrás cierra la ficha, después «Más» y después vuelve a Inicio.
 */
private val phoneMain = listOf(Section.INICIO, Section.PELIS, Section.SERIES, Section.BUSCAR)
private val phoneMore = listOf(Section.SAGAS, Section.EMPEZADAS, Section.PROXIMAMENTE, Section.INDEX, Section.AJUSTES)

@Composable
private fun PhoneRoot(update: UpdateState, lib: LibView) {
    var section by rememberSaveable { mutableStateOf(Section.INICIO) }
    var more by rememberSaveable { mutableStateOf(false) }
    val list = remember(section, more) { LazyListState() }
    val navColors = NavigationBarItemDefaults.colors(
        selectedIconColor = Fb.AcentoSuave, selectedTextColor = Fb.Texto,
        indicatorColor = Fb.AcentoSuaveFondo,
        unselectedIconColor = Fb.Texto2, unselectedTextColor = Fb.Texto2,
    )
    Scaffold(
        modifier = Modifier.spaceBackground(),
        containerColor = Color.Transparent,
        bottomBar = {
            NavigationBar(containerColor = Fb.Menu) {
                phoneMain.forEach { s ->
                    NavigationBarItem(
                        selected = s == section && !more,
                        onClick = { section = s; more = false; Nav.clear() },
                        icon = { Icon(s.icon, null) },
                        label = { Text(s.label, maxLines = 1) },
                        colors = navColors,
                    )
                }
                NavigationBarItem(
                    selected = more || section in phoneMore,
                    onClick = { more = true; Nav.clear() },
                    icon = { Icon(androidx.compose.material.icons.Icons.Outlined.MoreHoriz, null) },
                    label = { Text("Más", maxLines = 1) },
                    colors = navColors,
                )
            }
        },
    ) { pad ->
        // Beta 86: lo que se tocó en un widget (ficha o conectar con Simkl).
        val fromWidget = app.flarebelt.widget.WidgetNav.pending
        LaunchedEffect(fromWidget) {
            val w = fromWidget ?: return@LaunchedEffect
            app.flarebelt.widget.WidgetNav.pending = null
            more = false
            when {
                w == app.flarebelt.widget.WidgetNav.LOGIN -> {
                    Nav.clear(); section = Section.AJUSTES
                    if (!app.flarebelt.simkl.Simkl.connected) app.flarebelt.simkl.Simkl.startLogin()
                }
                w.startsWith("m") -> { Nav.clear(); Nav.open(app.flarebelt.ui.Level.MovieL(w)) }
                w.startsWith("t") -> { Nav.clear(); Nav.open(app.flarebelt.ui.Level.ShowL(w)) }
            }
        }
        BackHandler(enabled = Nav.stack.isNotEmpty() || more || section != Section.INICIO) {
            when {
                Nav.stack.isNotEmpty() -> Nav.back()
                more -> more = false
                else -> section = Section.INICIO
            }
        }
        Box(Modifier.fillMaxSize().padding(pad)) {
            if (Nav.stack.isEmpty()) {
                LazyColumn(
                    state = list,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (more) {
                        item { Text("Más", style = MaterialTheme.typography.headlineLarge, color = Fb.Texto) }
                        phoneMore.forEach { s ->
                            item(key = "mas/" + s.name) {
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Fb.Superficie)
                                        .clickable { section = s; more = false }.padding(horizontal = 18.dp, vertical = 20.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    Icon(s.icon, null, tint = if (s == section) Fb.AcentoSuave else Fb.Texto2)
                                    Text(s.label, color = Fb.Texto, style = MaterialTheme.typography.titleLarge)
                                }
                            }
                        }
                    } else {
                        item {
                            if (section == Section.INICIO) Logo(30)
                            else Text(section.label, style = MaterialTheme.typography.headlineLarge, color = Fb.Texto)
                        }
                        sectionItems(section, update, lib, compact = true, first = Modifier)
                    }
                }
            } else {
                LevelScreen(lib.lib, compact = true)
            }
        }
    }
}
