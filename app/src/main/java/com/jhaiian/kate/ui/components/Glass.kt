package com.jhaiian.kate.ui.components

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.core.content.ContextCompat
import com.jhaiian.kate.data.ArtworkColors
import com.jhaiian.kate.ui.theme.GlassPreferences
import com.jhaiian.kate.ui.theme.LocalClintColors
import com.jhaiian.kate.ui.theme.LookAndFeelSettings
import com.jhaiian.kate.ui.theme.MotionPreferences
import com.jhaiian.kate.ui.theme.kateNavBarColor
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.Shadow

@Immutable
data class GlassStyle(
    val level: Int,
    val surfaces: Set<String>,
    val live: Boolean,
    val blur: Dp,
    val tint: Float,
    val highlight: Float,
    val shadow: Float,
    val refraction: Float,
    val depth: Boolean,
    val fringe: Boolean,
    val ambient: Float
) {
    val lens: Boolean
        get() = live && level == GlassPreferences.LEVEL_LIQUID && refraction > 0f &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    fun surfaceAlpha(sampling: Boolean): Float = if (sampling) tint else tint + (1f - tint) * FrostedFallbackBoost

    fun covers(surface: String): Boolean = surface in surfaces
}

@Immutable
class GlassBackdrops(
    val scene: Backdrop,
    val chrome: Backdrop,
    val content: Backdrop? = null,
    val sceneBlurred: Boolean = true,
    val window: Backdrop? = null
)

val LocalGlassStyle = compositionLocalOf<GlassStyle?> { null }

val LocalGlassBackdrops = staticCompositionLocalOf<GlassBackdrops?> { null }

@Composable
fun rememberGlassStyle(look: LookAndFeelSettings): GlassStyle? {
    if (!look.glassEnabled) return null
    val context = LocalContext.current
    val powerSave = rememberPowerSaveMode()
    val lowRam = remember { context.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true }
    val saving = look.glassSaver && (powerSave || lowRam || look.animationSpeed == MotionPreferences.SPEED_OFF)
    return GlassStyle(
        level = look.glassLevel,
        surfaces = look.glassSurfaces,
        live = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !saving,
        blur = look.glassBlur.dp,
        tint = look.glassTint / 100f,
        highlight = look.glassHighlight / 100f,
        shadow = look.glassShadow / 100f,
        refraction = look.glassRefraction / 100f,
        depth = look.glassDepth,
        fringe = look.glassFringe,
        ambient = if (look.glassAmbient) look.glassAmbientStrength / 100f else 0f
    )
}

@Composable
fun rememberGlass(surface: String): GlassStyle? = LocalGlassStyle.current?.takeIf { it.covers(surface) }

@Composable
@ReadOnlyComposable
fun glassSampling(): Boolean = LocalGlassStyle.current?.live == true && LocalGlassBackdrops.current != null

@Composable
private fun rememberPowerSaveMode(): Boolean {
    val context = LocalContext.current
    val power = remember { context.getSystemService(PowerManager::class.java) }
    var saving by remember { mutableStateOf(power?.isPowerSaveMode == true) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context, intent: Intent) {
                saving = power?.isPowerSaveMode == true
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        saving = power?.isPowerSaveMode == true
        onDispose { context.unregisterReceiver(receiver) }
    }
    return saving
}

@Composable
fun rememberGlassLayer(style: GlassStyle?, base: Color = Color.Transparent, veil: Color = Color.Transparent): LayerBackdrop {
    val layer = rememberGraphicsLayer()
    val blurPx = with(LocalDensity.current) { (style?.blur ?: 0.dp).toPx() }
    val blurred = style != null && style.live && blurPx > 0f
    SideEffect {
        layer.renderEffect = if (blurred) BlurEffect(blurPx, blurPx, TileMode.Clamp) else null
    }
    return rememberLayerBackdrop(layer) {
        if (base.alpha > 0f) drawRect(base)
        drawContent()
        if (veil.alpha > 0f) drawRect(veil)
    }
}

@Composable
fun Modifier.kateSurface(surface: String, shape: Shape, color: Color): Modifier {
    val style = rememberGlass(surface) ?: return clip(shape).background(color)
    return glassPanel(style, shape, color)
}

@Composable
fun Modifier.glassPanel(style: GlassStyle, shape: Shape, tint: Color): Modifier {
    val backdrops = LocalGlassBackdrops.current
    return glass(style, backdrops?.scene, shape, tint, liveBlur = backdrops?.sceneBlurred == false)
}

@Composable
fun Modifier.glassChrome(style: GlassStyle, shape: Shape, tint: Color): Modifier =
    glass(style, LocalGlassBackdrops.current?.chrome, shape, tint, liveBlur = true)

@Composable
fun Modifier.glassFloating(style: GlassStyle, shape: Shape, tint: Color): Modifier {
    val backdrops = LocalGlassBackdrops.current
    val content = backdrops?.content
    val source = if (backdrops != null && content != null) rememberCombinedBackdrop(backdrops.scene, content) else backdrops?.scene
    return glass(style, source, shape, tint, liveBlur = content != null || backdrops?.sceneBlurred == false)
}

@Composable
fun Modifier.glassSource(layer: LayerBackdrop, vararg surfaces: String): Modifier {
    val style = LocalGlassStyle.current
    val record = glassSampling() && style != null && surfaces.any { style.covers(it) }
    return if (record) layerBackdrop(layer) else this
}

@Composable
fun Modifier.glass(
    style: GlassStyle,
    backdrop: Backdrop?,
    shape: Shape,
    tint: Color,
    liveBlur: Boolean,
    castShadow: Boolean = true
): Modifier {
    val sampled = backdrop?.takeIf { style.live }
    val source = sampled ?: emptyBackdrop()
    val fill = if (tint.alpha == 0f) tint else tint.copy(alpha = tint.alpha * style.surfaceAlpha(sampled != null))
    val shapeBlock = remember(shape) { { shape } }
    val effects: BackdropEffectScope.() -> Unit = remember(style, liveBlur) {
        {
            if (style.live) {
                if (style.level >= GlassPreferences.LEVEL_GLOSSY) vibrancy()
                if (liveBlur && style.blur > 0.dp) blur(style.blur.toPx())
                if (style.lens) refract(style)
            }
        }
    }
    val highlight: () -> Highlight? = remember(style) {
        {
            if (style.highlight <= 0f) {
                null
            } else {
                Highlight(
                    width = HighlightWidth,
                    alpha = style.highlight,
                    style = if (style.level >= GlassPreferences.LEVEL_GLOSSY) HighlightStyle.Default() else HighlightStyle.Plain()
                )
            }
        }
    }
    val shadow: (() -> Shadow?)? = remember(style, castShadow) {
        if (!castShadow || style.shadow <= 0f) {
            null
        } else {
            { Shadow(radius = ShadowRadius, color = ShadowColor, alpha = style.shadow) }
        }
    }
    val surface: (DrawScope.() -> Unit)? = remember(fill) {
        if (fill.alpha == 0f) null else ({ drawRect(fill) })
    }
    return drawBackdrop(
        backdrop = source,
        shape = shapeBlock,
        effects = effects,
        highlight = highlight,
        shadow = shadow,
        onDrawSurface = surface
    )
}

private fun BackdropEffectScope.refract(style: GlassStyle) {
    if (shape !is CornerBasedShape) return
    val maxHeight = size.minDimension / 2f
    if (maxHeight <= 0f) return
    val height = lerp(LensMinHeight.toPx(), LensMaxHeight.toPx(), style.refraction).coerceAtMost(maxHeight)
    val amount = lerp(LensMinAmount.toPx(), LensMaxAmount.toPx(), style.refraction)
    lens(height, amount, depthEffect = style.depth, chromaticAberration = style.fringe)
}

@Composable
fun GlassAmbientBackdrop(strength: Float, modifier: Modifier = Modifier) {
    val colors = LocalClintColors.current
    val artwork = ArtworkColors.seed?.let { Color(it.argb) } ?: colors.buttonBackground
    val alpha = (if (colors.isLight) AmbientLightAlpha else AmbientDarkAlpha) * strength
    val first = colors.primary.copy(alpha = alpha)
    val second = artwork.copy(alpha = alpha * 0.85f)
    val third = lerp(colors.primary, artwork, 0.5f).copy(alpha = alpha * 0.7f)
    Spacer(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                val span = size.maxDimension
                drawRect(Brush.radialGradient(listOf(first, Color.Transparent), Offset(size.width * 0.12f, size.height * 0.08f), span * 0.7f))
                drawRect(Brush.radialGradient(listOf(second, Color.Transparent), Offset(size.width * 0.96f, size.height * 0.5f), span * 0.6f))
                drawRect(Brush.radialGradient(listOf(third, Color.Transparent), Offset(size.width * 0.3f, size.height * 0.96f), span * 0.65f))
            }
    )
}

@Composable
fun GlassAmbientGlow(visible: Boolean = true) {
    val strength = LocalGlassStyle.current?.ambient ?: 0f
    if (visible && strength > 0f) GlassAmbientBackdrop(strength)
}

@Composable
fun ProvideGlassScene(scene: Backdrop?, content: @Composable () -> Unit) {
    val parent = LocalGlassBackdrops.current
    val backdrops = remember(scene, parent) {
        if (scene == null || parent == null) parent else GlassBackdrops(scene, parent.chrome, window = parent.window)
    }
    CompositionLocalProvider(LocalGlassBackdrops provides backdrops, content = content)
}

@Composable
fun ProvideGlassContent(layer: LayerBackdrop, content: @Composable () -> Unit) {
    val parent = LocalGlassBackdrops.current
    val backdrops = remember(layer, parent) { parent?.let { GlassBackdrops(it.scene, it.chrome, layer, it.sceneBlurred, it.window) } }
    CompositionLocalProvider(LocalGlassBackdrops provides backdrops, content = content)
}

@Composable
fun GlassSceneBox(
    modifier: Modifier = Modifier,
    glow: Boolean = true,
    veil: Boolean = false,
    backdrop: @Composable BoxScope.() -> Unit = {},
    content: @Composable BoxScope.() -> Unit
) {
    val style = LocalGlassStyle.current
    val colors = LocalClintColors.current
    val strength = style?.ambient?.takeIf { glow && it > 0f }
    val inner = if (veil && strength != null) colors.copy(background = colors.background.copy(alpha = GlassAmbientVeil)) else colors
    val sampling = glassSampling()
    val layer = rememberGlassLayer(style, veil = if (inner === colors) Color.Transparent else inner.background)
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .then(if (sampling) Modifier.layerBackdrop(layer) else Modifier)
                .background(colors.background)
        ) {
            backdrop()
            strength?.let { GlassAmbientBackdrop(it) }
        }
        CompositionLocalProvider(LocalClintColors provides inner) {
            ProvideGlassScene(layer.takeIf { sampling }) { content() }
        }
    }
}

@Composable
fun GlassTopBarScaffold(
    topBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (Dp) -> Unit
) {
    val style = rememberGlass(GlassPreferences.SURFACE_TOP_BARS)
    val tint = kateNavBarColor()
    if (style == null || !glassSampling()) {
        Column(modifier = modifier) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (style != null) Modifier.glass(style, null, GlassBarShape, tint, liveBlur = false) else Modifier)
            ) {
                topBar()
            }
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) { content(0.dp) }
        }
        return
    }
    val body = rememberLayerBackdrop()
    SubcomposeLayout(modifier = modifier) { constraints ->
        val bar = subcompose(TopBarSlot.Bar) {
            ProvideGlassContent(body) {
                Box(modifier = Modifier.fillMaxWidth().glassFloating(style, GlassBarShape, tint)) { topBar() }
            }
        }.map { it.measure(constraints.copy(minHeight = 0)) }
        val top = (bar.maxOfOrNull { it.height } ?: 0).toDp()
        val main = subcompose(TopBarSlot.Body) {
            Box(modifier = Modifier.fillMaxSize().layerBackdrop(body)) { content(top) }
        }.map { it.measure(constraints) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            main.forEach { it.place(0, 0) }
            bar.forEach { it.place(0, 0) }
        }
    }
}

private enum class TopBarSlot { Bar, Body }

private const val FrostedFallbackBoost = 0.6f
private const val AmbientDarkAlpha = 0.5f
private const val AmbientLightAlpha = 0.38f
const val GlassAmbientVeil = 0.3f
val GlassBarShape = RoundedCornerShape(0.dp)
private val HighlightWidth = 1.dp
private val ShadowRadius = 18.dp
private val ShadowColor = Color.Black.copy(alpha = 0.3f)
private val LensMinHeight = 8.dp
private val LensMaxHeight = 28.dp
private val LensMinAmount = 12.dp
private val LensMaxAmount = 64.dp
