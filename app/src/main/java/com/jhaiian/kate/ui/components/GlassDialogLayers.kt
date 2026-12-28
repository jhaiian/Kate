package com.jhaiian.kate.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import com.jhaiian.kate.ui.theme.GlassPreferences

@Stable
class GlassDialogHost {
    internal val entries = mutableStateListOf<GlassDialogEntry>()
    internal var coordinates: LayoutCoordinates? by mutableStateOf(null, neverEqualPolicy())
}

internal class GlassDialogEntry(val layer: GraphicsLayer) {
    var coordinates: LayoutCoordinates? by mutableStateOf(null, neverEqualPolicy())
}

val LocalGlassDialogHost = staticCompositionLocalOf<GlassDialogHost?> { null }

fun Modifier.glassDialogLayers(host: GlassDialogHost): Modifier = this
    .onGloballyPositioned { host.coordinates = it }
    .drawWithContent {
        drawContent()
        val root = host.coordinates?.takeIf { it.isAttached } ?: return@drawWithContent
        host.entries.forEach { entry ->
            val source = entry.coordinates?.takeIf { it.isAttached } ?: return@forEach
            val matrix = Matrix()
            root.transformFrom(source, matrix)
            withTransform({ transform(matrix) }) { drawLayer(entry.layer) }
        }
    }

@Composable
fun GlassDialogLayer(content: @Composable () -> Unit) {
    val host = LocalGlassDialogHost.current
    val backdrops = LocalGlassBackdrops.current
    val window = backdrops?.window
    val relocate = host != null && window != null && rememberGlass(GlassPreferences.SURFACE_DIALOGS) != null
    val layer = rememberGraphicsLayer()
    val entry = remember(layer) { GlassDialogEntry(layer) }
    DisposableEffect(host, entry, relocate) {
        val target = host.takeIf { relocate }
        target?.entries?.add(entry)
        onDispose { target?.entries?.remove(entry) }
    }
    val dialogBackdrops = remember(window, backdrops) {
        window?.let { GlassBackdrops(scene = it, chrome = it, sceneBlurred = false, window = it) } ?: backdrops
    }
    CompositionLocalProvider(LocalGlassBackdrops provides if (relocate) dialogBackdrops else backdrops) {
        Box(
            modifier = if (relocate) {
                Modifier
                    .onGloballyPositioned { entry.coordinates = it }
                    .drawWithContent { layer.record { this@drawWithContent.drawContent() } }
            } else {
                Modifier
            }
        ) {
            content()
        }
    }
}
