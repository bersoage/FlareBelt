package app.flarebelt.ui

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay

/** Ajustes de la animación de inicio (beta 99, Ber): prendida y con sonido de entrada. */
object IntroPref {
    private fun p(ctx: Context) = ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
    fun on(ctx: Context) = p(ctx).getBoolean("intro", true)
    fun sound(ctx: Context) = p(ctx).getBoolean("intro_sonido", true)
    fun setOn(ctx: Context, v: Boolean) { p(ctx).edit().putBoolean("intro", v).apply() }
    fun setSound(ctx: Context, v: Boolean) { p(ctx).edit().putBoolean("intro_sonido", v).apply() }

    /** Una sola vez por arranque de la app: no al volver del reproductor, ni al girar, ni al cambiar el modo. */
    var shown = false

    /** Mientras se ve, cualquier botón del control la saltea (MainActivity.dispatchKeyEvent). */
    var playing by mutableStateOf(false)
}

/**
 * Animación de inicio (beta 99): el video de Ber (res/raw/intro_flarebelt.mp4, cortado antes de que aparezca la
 * caja negra) a pantalla completa sobre negro. Al terminar se funde y queda la app, que ya se armó debajo.
 * TextureView y no VideoView: la de superficie no se puede fundir.
 */
@Composable
fun IntroOverlay() {
    val ctx = LocalContext.current
    var visible by remember { mutableStateOf(IntroPref.playing) }
    LaunchedEffect(IntroPref.playing) { if (!IntroPref.playing) visible = false }
    // Red de seguridad: si el video no arranca o se traba, a los 4 s se va igual.
    LaunchedEffect(Unit) { delay(4_000); IntroPref.playing = false }
    AnimatedVisibility(visible, enter = fadeIn(tween(0)), exit = fadeOut(tween(450))) {
        // Beta 105 (Ber): en el teléfono el video no tiene que parecer una franja pegada sobre negro. Detrás va
        // azul noche (el tono del video) que llega a negro en degradado arriba y abajo, y aparece de a poco junto
        // con el video (que arranca negro); los bordes de arriba y abajo del video se funden con ese fondo.
        var lit by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { lit = true }
        val k by androidx.compose.animation.core.animateFloatAsState(
            if (lit) 1f else 0f, tween(durationMillis = 900, delayMillis = 250), label = "introFondo",
        )
        val navy = Color(0xFF000814).copy(alpha = k)
        Box(
            Modifier.fillMaxSize().background(Color.Black)
                .drawBehind {
                    drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.3f to navy, 0.7f to navy, 1f to Color.Transparent))
                }
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { IntroPref.playing = false },
            contentAlignment = Alignment.Center,
        ) {
            val player = remember { arrayOfNulls<MediaPlayer>(1) }
            DisposableEffect(Unit) { onDispose { runCatching { player[0]?.release() }; player[0] = null } }
            Box(Modifier.aspectRatio(16f / 9f)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { c ->
                    TextureView(c).apply {
                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                                runCatching {
                                    val mp = MediaPlayer()
                                    player[0] = mp
                                    mp.setSurface(Surface(st))
                                    mp.setDataSource(c, Uri.parse("android.resource://${c.packageName}/${app.flarebelt.R.raw.intro_flarebelt}"))
                                    if (!IntroPref.sound(ctx)) mp.setVolume(0f, 0f)
                                    mp.setOnPreparedListener { it.start() }
                                    mp.setOnCompletionListener { IntroPref.playing = false }
                                    mp.setOnErrorListener { _, _, _ -> IntroPref.playing = false; true }
                                    mp.prepareAsync()
                                }.onFailure { IntroPref.playing = false }
                            }
                            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
                            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean = true
                            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                        }
                    }
                },
            )
            // Bordes de arriba y abajo del video fundidos con el fondo (18 % de su alto cada uno), solo si el video
            // no llena el alto de la pantalla (teléfono parado); en la tele queda tal cual.
            val conf = androidx.compose.ui.platform.LocalConfiguration.current
            if (conf.screenHeightDp > conf.screenWidthDp * 9 / 16 + 8) Box(
                Modifier.matchParentSize().drawBehind {
                    val f = size.height * 0.18f
                    val edge = Color.Black.copy(alpha = 1f).let { androidx.compose.ui.graphics.lerp(it, Color(0xFF000814), k) }
                    drawRect(Brush.verticalGradient(0f to edge, 1f to edge.copy(alpha = 0f), startY = 0f, endY = f), size = size.copy(height = f))
                    drawRect(
                        Brush.verticalGradient(0f to edge.copy(alpha = 0f), 1f to edge, startY = size.height - f, endY = size.height),
                        topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - f), size = size.copy(height = f),
                    )
                },
            )
            }
        }
    }
}
