package com.namazim.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.namazim.app.wallpaper.Backdrop
import com.namazim.app.wallpaper.BackdropImage
import com.namazim.app.wallpaper.Overlay
import com.namazim.app.wallpaper.OverlayPainter
import com.namazim.app.wallpaper.OverlayPosition
import com.namazim.app.wallpaper.STILL_TIME
import com.namazim.app.wallpaper.Scene
import com.namazim.app.wallpaper.SceneRenderer
import com.namazim.app.wallpaper.loadBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * The chosen picture with the hour and the weather painted on it, as large as [modifier] says.
 * With [animate] off it stands still. See [SceneRenderer.draw] for [focus] and [readable].
 */
@Composable
fun SceneView(
    backdrop: Backdrop,
    scene: Scene,
    modifier: Modifier = Modifier,
    effects: Boolean = true,
    animate: Boolean = true,
    focus: Boolean = false,
    readable: Boolean = true,
    overlay: Overlay? = null,
    overlayPosition: OverlayPosition = OverlayPosition.BOTTOM,
) {
    val context = LocalContext.current
    var area by remember { mutableStateOf(IntSize.Zero) }
    val image by produceState<BackdropImage?>(null, backdrop.id, area) {
        if (area != IntSize.Zero) {
            value = withContext(Dispatchers.IO) { loadBackdrop(context, backdrop, area.width, area.height) }
        }
    }
    val renderer = remember(scene, effects) { SceneRenderer(scene, effects) }
    val panel = remember(overlay, overlayPosition, area) {
        if (overlay == null || area == IntSize.Zero) null else OverlayPainter.render(overlay, area.width, area.height, overlayPosition)
    }
    var time by remember { mutableFloatStateOf(STILL_TIME) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(renderer, animate, owner) {
        if (!animate || !renderer.animated) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val start = withFrameNanos { it }
            while (true) {
                withFrameNanos { time = (it - start) / 1_000_000_000f }
                // Drifting clouds and twinkling stars don't need every frame.
                if (!renderer.falling) delay(60)
            }
        }
    }
    Canvas(modifier.clipToBounds().onSizeChanged { area = it }) {
        drawIntoCanvas {
            renderer.draw(it.nativeCanvas, image, area.width, area.height, time, focus = focus, readable = readable)
            panel?.let { p -> it.nativeCanvas.drawBitmap(p.bitmap, p.x, p.y, null) }
        }
    }
}
