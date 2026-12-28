package com.jhaiian.kate.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import com.jhaiian.kate.ui.theme.GlassPreferences
import com.kyant.backdrop.Backdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.roundToInt

@Composable
fun ProvideSeparateWindowGlass(content: @Composable () -> Unit) {
    val backdrop = rememberWindowBackdrop()
    val backdrops = remember(backdrop) { backdrop?.let { GlassBackdrops(it, it, sceneBlurred = false) } }
    CompositionLocalProvider(
        LocalGlassBackdrops provides backdrops,
        LocalGlassDialogHost provides null,
        content = content
    )
}

@Composable
private fun rememberWindowBackdrop(): Backdrop? {
    val capture = rememberGlass(GlassPreferences.SURFACE_DIALOGS)?.live == true
    val context = LocalContext.current
    val backdrop = remember { LiveWindowBackdrop() }
    LaunchedEffect(capture, context) {
        val window = context.findWindow()
        if (capture && window != null) backdrop.stream(window)
    }
    return backdrop.takeIf { capture && it.ready }
}

private class WindowFrame(val image: ImageBitmap, val origin: Offset, val size: IntSize)

@Stable
private class LiveWindowBackdrop : Backdrop {

    var ready by mutableStateOf(false)
        private set

    private var frame: WindowFrame? by mutableStateOf(null, neverEqualPolicy())

    override val isCoordinatesDependent: Boolean = true

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?
    ) {
        val current = frame ?: return
        val position = coordinates?.takeIf { it.isAttached }?.positionOnScreen() ?: return
        val offset = position - current.origin
        translate(-offset.x, -offset.y) {
            drawImage(current.image, dstSize = current.size)
        }
    }

    suspend fun stream(window: Window) {
        val buffers = arrayOfNulls<Bitmap>(2)
        var index = 0
        try {
            while (true) {
                val decor = window.peekDecorView()
                val width = ((decor?.width ?: 0) * SnapshotScale).roundToInt()
                val height = ((decor?.height ?: 0) * SnapshotScale).roundToInt()
                if (decor == null || width <= 0 || height <= 0) {
                    delay(RetryDelayMillis)
                    continue
                }
                val bitmap = buffers[index]?.takeIf { it.width == width && it.height == height }
                    ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { buffers[index] = it }
                if (copyWindow(window, bitmap)) {
                    val location = IntArray(2)
                    decor.getLocationOnScreen(location)
                    frame = WindowFrame(
                        image = bitmap.asImageBitmap(),
                        origin = Offset(location[0].toFloat(), location[1].toFloat()),
                        size = IntSize(decor.width, decor.height)
                    )
                    ready = true
                    index = 1 - index
                    delay(FrameDelayMillis)
                } else {
                    delay(RetryDelayMillis)
                }
            }
        } finally {
            ready = false
            frame = null
        }
    }
}

private suspend fun copyWindow(window: Window, bitmap: Bitmap): Boolean = suspendCancellableCoroutine { continuation ->
    try {
        PixelCopy.request(
            window,
            bitmap,
            { result -> continuation.resume(result == PixelCopy.SUCCESS) },
            Handler(Looper.getMainLooper())
        )
    } catch (_: IllegalArgumentException) {
        continuation.resume(false)
    }
}

private tailrec fun Context.findWindow(): Window? = when (this) {
    is Activity -> window
    is ContextWrapper -> baseContext.findWindow()
    else -> null
}

private const val SnapshotScale = 0.5f
private const val FrameDelayMillis = 33L
private const val RetryDelayMillis = 250L
