package com.jhaiian.kate.ui.settings

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BatterySaver
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.BubbleChart
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Gradient
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Looks
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.WebAsset
import androidx.compose.material.icons.outlined.Waves
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jhaiian.kate.R
import com.jhaiian.kate.ui.components.KateIcon
import com.jhaiian.kate.ui.components.LocalGlassStyle
import com.jhaiian.kate.ui.components.LocalKateHaptics
import com.jhaiian.kate.ui.theme.GlassPreferences
import com.jhaiian.kate.ui.theme.LocalClintColors
import com.jhaiian.kate.ui.theme.LookAndFeelSettings
import kotlin.math.roundToInt

private class GlassSurfaceRow(val key: String, val icon: ImageVector, val titleRes: Int, val summaryRes: Int)

private val LiveBlurSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

private val LiquidSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

private val GlassLevels = listOf(
    GlassPreferences.LEVEL_FROSTED.toString() to R.string.glass_level_frosted,
    GlassPreferences.LEVEL_GLOSSY.toString() to R.string.glass_level_glossy,
    GlassPreferences.LEVEL_LIQUID.toString() to R.string.glass_level_liquid
)

private val GlassSurfaceRows = listOf(
    GlassSurfaceRow(GlassPreferences.SURFACE_NAVIGATION, Icons.Outlined.Explore, R.string.glass_surface_navigation, R.string.glass_surface_navigation_summary),
    GlassSurfaceRow(GlassPreferences.SURFACE_TOP_BARS, Icons.Outlined.WebAsset, R.string.glass_surface_top_bars, R.string.glass_surface_top_bars_summary),
    GlassSurfaceRow(GlassPreferences.SURFACE_MINI_PLAYER, Icons.Outlined.MusicNote, R.string.glass_surface_mini_player, R.string.glass_surface_mini_player_summary),
    GlassSurfaceRow(GlassPreferences.SURFACE_DIALOGS, Icons.Outlined.ViewAgenda, R.string.glass_surface_dialogs, R.string.glass_surface_dialogs_summary),
    GlassSurfaceRow(GlassPreferences.SURFACE_PLAYER_CONTROLS, Icons.Outlined.PlayCircle, R.string.glass_surface_player_controls, R.string.glass_surface_player_controls_summary),
    GlassSurfaceRow(GlassPreferences.SURFACE_ARTWORK, Icons.Outlined.Album, R.string.glass_surface_artwork, R.string.glass_surface_artwork_summary),
    GlassSurfaceRow(GlassPreferences.SURFACE_LIST_CARDS, Icons.Outlined.LibraryMusic, R.string.glass_surface_list_cards, R.string.glass_surface_list_cards_summary),
    GlassSurfaceRow(GlassPreferences.SURFACE_SETTINGS_CARDS, Icons.Outlined.Settings, R.string.glass_surface_settings_cards, R.string.glass_surface_settings_cards_summary)
)

private fun effectiveGlassLevel(level: Int): Int =
    if (level == GlassPreferences.LEVEL_LIQUID && !LiquidSupported) GlassPreferences.LEVEL_GLOSSY else level

@Composable
internal fun glassSummary(settings: LookAndFeelSettings): String {
    if (!settings.glassEnabled) return stringResource(R.string.glass_summary_off)
    val level = effectiveGlassLevel(settings.glassLevel).toString()
    return stringResource(GlassLevels.first { it.first == level }.second)
}

@Composable
fun GlassLookScreen(
    settings: LookAndFeelSettings,
    onSettingsChange: (LookAndFeelSettings) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalClintColors.current
    var confirmReset by remember { mutableStateOf(false) }
    LookAndFeelPage(
        title = stringResource(R.string.glass_title),
        onBack = onBack,
        onReset = { confirmReset = true },
        modifier = modifier,
        overlay = {
            ResetDefaultsDialog(
                visible = confirmReset,
                message = stringResource(R.string.glass_reset_message),
                onConfirm = {
                    confirmReset = false
                    onSettingsChange(settings.withDefaultGlass())
                },
                onDismiss = { confirmReset = false }
            )
        }
    ) {
        SettingsCard {
            SettingsSwitchRow(
                icon = Icons.Outlined.BubbleChart,
                title = stringResource(R.string.glass_enable_title),
                subtitle = stringResource(R.string.glass_enable_summary),
                checked = settings.glassEnabled,
                colors = colors,
                onCheckedChange = { onSettingsChange(settings.copy(glassEnabled = it)) }
            )
        }
        if (settings.glassEnabled) {
            GlassLevelSection(settings, onSettingsChange)
            GlassFinishSection(settings, onSettingsChange)
            GlassSurfacesSection(settings, onSettingsChange)
            GlassBackgroundSection(settings, onSettingsChange)
            GlassPowerSection(settings, onSettingsChange)
        }
    }
}

@Composable
private fun GlassLevelSection(settings: LookAndFeelSettings, onSettingsChange: (LookAndFeelSettings) -> Unit) {
    val colors = LocalClintColors.current
    val haptics = LocalKateHaptics.current
    val level = effectiveGlassLevel(settings.glassLevel)
    Spacer(modifier = Modifier.height(20.dp))
    SectionHeader(stringResource(R.string.glass_section_level), colors.primary)
    SettingsCard {
        ChoiceTiles(
            options = GlassLevels,
            selected = level.toString(),
            onSelect = {
                haptics.click()
                onSettingsChange(settings.copy(glassLevel = it.toInt()))
            },
            disabled = if (LiquidSupported) emptySet() else setOf(GlassPreferences.LEVEL_LIQUID.toString()),
            icon = { key, tint ->
                KateIcon(
                    imageVector = when (key.toInt()) {
                        GlassPreferences.LEVEL_FROSTED -> Icons.Outlined.BlurOn
                        GlassPreferences.LEVEL_LIQUID -> Icons.Outlined.Waves
                        else -> Icons.Outlined.AutoAwesome
                    },
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(28.dp)
                )
            }
        )
        GlassHints(
            listOfNotNull(
                stringResource(
                    when (level) {
                        GlassPreferences.LEVEL_FROSTED -> R.string.glass_level_frosted_summary
                        GlassPreferences.LEVEL_LIQUID -> R.string.glass_level_liquid_summary
                        else -> R.string.glass_level_glossy_summary
                    }
                ),
                if (LiquidSupported) null else stringResource(R.string.glass_level_liquid_unsupported)
            )
        )
    }
}

@Composable
private fun GlassFinishSection(settings: LookAndFeelSettings, onSettingsChange: (LookAndFeelSettings) -> Unit) {
    val colors = LocalClintColors.current
    Spacer(modifier = Modifier.height(20.dp))
    SectionHeader(stringResource(R.string.glass_section_finish), colors.primary)
    SettingsCard {
        if (LiveBlurSupported) {
            FineTuneSlider(
                title = stringResource(R.string.glass_blur_title),
                value = settings.glassBlur.toFloat(),
                range = 0f..GlassPreferences.MAX_BLUR.toFloat(),
                format = { "${it.roundToInt()}" },
                onCommit = { onSettingsChange(settings.copy(glassBlur = it.roundToInt())) }
            )
        }
        GlassPercentSlider(stringResource(R.string.glass_tint_title), settings.glassTint) {
            onSettingsChange(settings.copy(glassTint = it))
        }
        GlassPercentSlider(stringResource(R.string.glass_highlight_title), settings.glassHighlight) {
            onSettingsChange(settings.copy(glassHighlight = it))
        }
        GlassPercentSlider(stringResource(R.string.glass_shadow_title), settings.glassShadow) {
            onSettingsChange(settings.copy(glassShadow = it))
        }
        if (effectiveGlassLevel(settings.glassLevel) == GlassPreferences.LEVEL_LIQUID) {
            GlassPercentSlider(stringResource(R.string.glass_refraction_title), settings.glassRefraction) {
                onSettingsChange(settings.copy(glassRefraction = it))
            }
            RowDivider(colors.divider)
            SettingsSwitchRow(
                icon = Icons.Outlined.Layers,
                title = stringResource(R.string.glass_depth_title),
                subtitle = stringResource(R.string.glass_depth_summary),
                checked = settings.glassDepth,
                colors = colors,
                onCheckedChange = { onSettingsChange(settings.copy(glassDepth = it)) }
            )
            RowDivider(colors.divider)
            SettingsSwitchRow(
                icon = Icons.Outlined.Looks,
                title = stringResource(R.string.glass_fringe_title),
                subtitle = stringResource(R.string.glass_fringe_summary),
                checked = settings.glassFringe,
                colors = colors,
                onCheckedChange = { onSettingsChange(settings.copy(glassFringe = it)) }
            )
        }
        GlassHints(
            listOfNotNull(
                stringResource(R.string.glass_finish_hint),
                if (LiveBlurSupported) null else stringResource(R.string.glass_blur_unsupported)
            )
        )
    }
}

@Composable
private fun GlassSurfacesSection(settings: LookAndFeelSettings, onSettingsChange: (LookAndFeelSettings) -> Unit) {
    val colors = LocalClintColors.current
    Spacer(modifier = Modifier.height(20.dp))
    SectionHeader(stringResource(R.string.glass_section_surfaces), colors.primary)
    SettingsCard {
        GlassSurfaceRows.forEachIndexed { index, row ->
            if (index > 0) RowDivider(colors.divider)
            SettingsSwitchRow(
                icon = row.icon,
                title = stringResource(row.titleRes),
                subtitle = stringResource(row.summaryRes),
                checked = row.key in settings.glassSurfaces,
                colors = colors,
                onCheckedChange = { on ->
                    val surfaces = if (on) settings.glassSurfaces + row.key else settings.glassSurfaces - row.key
                    onSettingsChange(settings.copy(glassSurfaces = surfaces))
                }
            )
        }
    }
}

@Composable
private fun GlassBackgroundSection(settings: LookAndFeelSettings, onSettingsChange: (LookAndFeelSettings) -> Unit) {
    val colors = LocalClintColors.current
    Spacer(modifier = Modifier.height(20.dp))
    SectionHeader(stringResource(R.string.glass_section_background), colors.primary)
    SettingsCard {
        SettingsSwitchRow(
            icon = Icons.Outlined.Gradient,
            title = stringResource(R.string.glass_ambient_title),
            subtitle = stringResource(R.string.glass_ambient_summary),
            checked = settings.glassAmbient,
            colors = colors,
            onCheckedChange = { onSettingsChange(settings.copy(glassAmbient = it)) }
        )
        if (settings.glassAmbient) {
            RowDivider(colors.divider)
            GlassPercentSlider(stringResource(R.string.glass_ambient_strength_title), settings.glassAmbientStrength) {
                onSettingsChange(settings.copy(glassAmbientStrength = it))
            }
            if (settings.appBackgroundImage.isNotEmpty()) {
                GlassHints(listOf(stringResource(R.string.glass_ambient_image_hint)))
            }
        }
    }
}

@Composable
private fun GlassPowerSection(settings: LookAndFeelSettings, onSettingsChange: (LookAndFeelSettings) -> Unit) {
    val colors = LocalClintColors.current
    val style = LocalGlassStyle.current
    Spacer(modifier = Modifier.height(20.dp))
    SectionHeader(stringResource(R.string.glass_section_power), colors.primary)
    SettingsCard {
        SettingsSwitchRow(
            icon = Icons.Outlined.BatterySaver,
            title = stringResource(R.string.glass_saver_title),
            subtitle = stringResource(R.string.glass_saver_summary),
            checked = settings.glassSaver,
            colors = colors,
            onCheckedChange = { onSettingsChange(settings.copy(glassSaver = it)) }
        )
        if (LiveBlurSupported && style != null && !style.live) {
            GlassHints(listOf(stringResource(R.string.glass_saver_active)))
        }
    }
}

@Composable
private fun GlassPercentSlider(title: String, percent: Int, onCommit: (Int) -> Unit) {
    val max = GlassPreferences.MAX_PERCENT.toFloat()
    FineTuneSlider(
        title = title,
        value = percent / max,
        range = 0f..1f,
        format = ::percentLabel,
        onCommit = { onCommit((it * max).roundToInt()) }
    )
}

@Composable
private fun GlassHints(lines: List<String>) {
    val colors = LocalClintColors.current
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp)
    ) {
        lines.forEach { line ->
            Text(text = line, style = MaterialTheme.typography.bodySmall, color = colors.secondaryText)
        }
    }
}
