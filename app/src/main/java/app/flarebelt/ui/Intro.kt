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
        Box(
            Modifier.fillMaxSize().background(Color.Black)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { IntroPref.playing = false },
            contentAlignment = Alignment.Center,
        ) {
            val player = remember { arrayOfNulls<MediaPlayer>(1) }
            DisposableEffect(Unit) { onDispose { runCatching { player[0]?.release() }; player[0] = null } }
            AndroidView(
                modifier = Modifier.aspectRatio(16f / 9f),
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
        }
    }
}
