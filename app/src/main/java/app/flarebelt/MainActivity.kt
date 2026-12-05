package app.flarebelt

import android.app.UiModeManager
import android.content.res.Configuration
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
import app.flarebelt.ui.CrashDialog
import app.flarebelt.diag.Crash
import app.flarebelt.ui.MissingDialog
import app.flarebelt.ui.Section
import app.flarebelt.ui.sectionItems
import app.flarebelt.scan.Library
import app.flarebelt.scan.buildItems
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.flarebelt.ui.focusRing
import app.flarebelt.update.UpdateDialog
import app.flarebelt.update.UpdateState
import app.flarebelt.update.Updater

class MainActivity : ComponentActivity() {
    private val update = UpdateState()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Crash.install(this)
        val tv = isTv()
        if (!tv) enableEdgeToEdge()
        Updater.cleanup(this)
        Library.init(this)
        setContent {
            FlareTheme {
                val lib = rememberLib()
                if (tv) TvRoot(update, lib) else PhoneRoot(update, lib)
                UpdateDialog(update)
                if (!update.showDialog) Library.asks.firstOrNull()?.let { MissingDialog(it) }
                CrashDialog()
            }
        }
    }

    /** Cada vez que se entra: busca betas nuevas y escanea (docs/REQUISITOS.md §2 y §11). */
    override fun onStart() {
        super.onStart()
        lifecycleScope.launch { update.checkOnStart() }
        lifecycleScope.launch { Library.autoScan() }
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
    val sourcesFlow = remember { Library.dao.sources() }
    val filesFlow = remember { Library.dao.files() }
    val sources by sourcesFlow.collectAsState(initial = emptyList())
    val files by filesFlow.collectAsState(initial = emptyList())
    val pcsFlow = remember { Library.dao.pcs() }
    val pcs by pcsFlow.collectAsState(initial = emptyList())
    val view by produceState(LibView(emptyList(), emptyList(), emptyMap()), sources, files, pcs) {
        value = withContext(Dispatchers.Default) {
            LibView(sources, buildItems(sources, files), files.groupingBy { it.sourceId }.eachCount(), pcs)
        }
    }
    return view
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
    val list = remember(section) { LazyListState() }
    // Volver: por ahora solo existe el nivel 1, así que sube al menú. Con un cartel abierto lo cierra el cartel.
    BackHandler(enabled = inContent) { runCatching { menu.getValue(section).requestFocus() } }
    LaunchedEffect(Unit) { runCatching { menu.getValue(Section.INICIO).requestFocus() } }

    Row(Modifier.fillMaxSize().background(Fb.Fondo)) {
        Column(
            Modifier.width(260.dp).fillMaxHeight().background(Fb.Menu).padding(horizontal = 20.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(Modifier.padding(start = 12.dp, bottom = 28.dp)) { Logo(28) }
            Section.entries.forEach { s ->
                val selected = s == section
                Row(
                    Modifier
                        .fillMaxWidth()
                        .focusRequester(menu.getValue(s))
                        .focusProperties { right = content }
                        .onFocusChanged { if (it.isFocused) section = s }
                        .focusRing(RoundedCornerShape(14.dp))
                        .background(if (selected) Fb.AcentoSuaveFondo else Fb.Menu, RoundedCornerShape(12.dp))
                        .clickable { section = s }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(s.icon, null, tint = if (selected) Fb.AcentoSuave else Fb.Texto2, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(14.dp))
                    Text(
                        s.label,
                        color = if (selected) Fb.Texto else Fb.Texto2,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
        LazyColumn(
            state = list,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .onFocusChanged { inContent = it.hasFocus }
                // ← sin nada más a la izquierda: al menú, al ítem de esta sección. ↑ ↓ → en el borde: se queda.
                .focusProperties {
                    exit = { dir -> if (dir == FocusDirection.Left) menu.getValue(section) else FocusRequester.Cancel }
                }
                .focusRequester(content)
                // Sin "plan B" a un elemento puntual: si no hay a quién volver, entra al primero que exista
                // (apuntar a uno que todavía no se dibujó cerraba la app, beta 8).
                .focusRestorer()
                .focusGroup(),
            contentPadding = PaddingValues(horizontal = 48.dp, vertical = 40.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item { Text(section.label, style = MaterialTheme.typography.displayMedium, color = Fb.Texto) }
            sectionItems(section, update, lib, compact = false, first = Modifier)
        }
    }
}

/** Teléfono: barra de abajo con lo básico (la interfaz de teléfono completa viene al final). */
private val phoneSections = listOf(Section.INICIO, Section.PELIS, Section.SERIES, Section.AJUSTES)

@Composable
private fun PhoneRoot(update: UpdateState, lib: LibView) {
    var section by rememberSaveable { mutableStateOf(Section.INICIO) }
    val list = remember(section) { LazyListState() }
    Scaffold(
        containerColor = Fb.Fondo,
        bottomBar = {
            NavigationBar(containerColor = Fb.Menu) {
                phoneSections.forEach { s ->
                    NavigationBarItem(
                        selected = s == section,
                        onClick = { section = s },
                        icon = { Icon(s.icon, null) },
                        label = { Text(s.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Fb.AcentoSuave, selectedTextColor = Fb.Texto,
                            indicatorColor = Fb.AcentoSuaveFondo,
                            unselectedIconColor = Fb.Texto2, unselectedTextColor = Fb.Texto2,
                        ),
                    )
                }
            }
        },
    ) { pad ->
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                if (section == Section.INICIO) Logo(30)
                else Text(section.label, style = MaterialTheme.typography.headlineLarge, color = Fb.Texto)
            }
            sectionItems(section, update, lib, compact = true, first = Modifier)
        }
    }
}
