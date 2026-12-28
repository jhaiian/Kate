package com.jhaiian.kate.ui.tags

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jhaiian.kate.R
import com.jhaiian.kate.data.AutoTagCandidate
import com.jhaiian.kate.data.AutoTagItem
import com.jhaiian.kate.data.AutoTagPhase
import com.jhaiian.kate.data.AutoTagResult
import com.jhaiian.kate.data.AutoTagStatus
import com.jhaiian.kate.data.AutoTagStore
import com.jhaiian.kate.data.TagLookup
import com.jhaiian.kate.ui.components.DialogButtonRole
import com.jhaiian.kate.ui.components.KateActionButton
import com.jhaiian.kate.ui.components.KateDialog
import com.jhaiian.kate.ui.components.KateDialogActions
import com.jhaiian.kate.ui.components.KateIcon
import com.jhaiian.kate.ui.components.KateIconButton
import com.jhaiian.kate.ui.components.KateTextButton
import com.jhaiian.kate.ui.components.LocalKateHaptics
import com.jhaiian.kate.ui.components.buttonTint
import com.jhaiian.kate.ui.components.kateSurface
import com.jhaiian.kate.ui.theme.ClintSwitch
import com.jhaiian.kate.ui.theme.GlassPreferences
import com.jhaiian.kate.ui.theme.LocalClintColors

private val ContentMaxWidth = 760.dp
private val DialogMaxWidth = 480.dp
private val CardCorner = 16.dp
private val DialogCorner = 24.dp

@Composable
fun AutoTagHost() {
    val context = LocalContext.current
    val phase = AutoTagStore.phase
    val pending = AutoTagStore.pendingTracks
    val visible = AutoTagStore.panelVisible
    val result = AutoTagStore.result
    var lastResult by remember { mutableStateOf<AutoTagResult?>(null) }
    var lastCount by remember { mutableIntStateOf(0) }
    var consentOverwrite by remember { mutableStateOf<Boolean?>(null) }
    SideEffect {
        if (result != null) lastResult = result
        if (pending.isNotEmpty()) lastCount = pending.size
    }
    val showResult = visible && result != null && phase == AutoTagPhase.REVIEW
    val showStart = visible && !showResult && pending.isNotEmpty() && phase == AutoTagPhase.IDLE
    val showResume = visible && !showResult && pending.isNotEmpty() && phase == AutoTagPhase.REVIEW
    val showProgress = visible && (phase == AutoTagPhase.MATCHING || phase == AutoTagPhase.APPLYING)
    val showReview = visible && phase == AutoTagPhase.REVIEW && pending.isEmpty()

    AnimatedVisibility(
        visible = showReview,
        enter = fadeIn(tween(220)) + slideInVertically(tween(280)) { it / 8 },
        exit = fadeOut(tween(180)) + slideOutVertically(tween(200)) { it / 10 }
    ) {
        AutoTagReview()
    }
    AutoTagStartDialog(
        visible = showStart,
        count = lastCount,
        onStart = { overwrite ->
            if (TagLookup.isEnabled(context)) AutoTagStore.start(context, overwrite) else consentOverwrite = overwrite
        },
        onDismiss = { AutoTagStore.dismissPending() }
    )
    AutoTagResumeDialog(
        visible = showResume,
        onReview = { AutoTagStore.resumeReview() },
        onStartOver = { AutoTagStore.startOver(context) },
        onDismiss = { AutoTagStore.dismissPending() }
    )
    AutoTagProgressDialog(visible = showProgress)
    AutoTagResultDialog(visible = showResult, result = result ?: lastResult)
    TagLookupConsentDialog(
        visible = consentOverwrite != null,
        message = stringResource(R.string.auto_tag_consent_message),
        onConfirm = {
            val overwrite = consentOverwrite == true
            consentOverwrite = null
            TagLookup.setEnabled(context, true)
            AutoTagStore.start(context, overwrite)
        },
        onDismiss = { consentOverwrite = null }
    )
}

@Composable
private fun DialogCard(content: @Composable () -> Unit) {
    val colors = LocalClintColors.current
    val shape = RoundedCornerShape(DialogCorner)
    Column(
        modifier = Modifier
            .padding(horizontal = 24.dp, vertical = 16.dp)
            .widthIn(max = DialogMaxWidth)
            .kateSurface(GlassPreferences.SURFACE_DIALOGS, shape, colors.cardBackground)
            .border(BorderStroke(1.dp, colors.divider.copy(alpha = 0.6f)), shape)
            .verticalScroll(rememberScrollState())
    ) {
        content()
    }
}

@Composable
private fun DialogTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = LocalClintColors.current.onSurface,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 8.dp)
    )
}

@Composable
private fun DialogBody(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = LocalClintColors.current.secondaryText,
        modifier = modifier.padding(horizontal = 20.dp)
    )
}

@Composable
private fun AutoTagStartDialog(visible: Boolean, count: Int, onStart: (Boolean) -> Unit, onDismiss: () -> Unit) {
    val colors = LocalClintColors.current
    val haptics = LocalKateHaptics.current
    KateDialog(visible = visible, onDismiss = onDismiss) {
        var overwrite by remember { mutableStateOf(false) }
        DialogCard {
            DialogTitle(stringResource(R.string.auto_tag_start_title))
            DialogBody(stringResource(R.string.auto_tag_start_message))
            Text(
                text = stringResource(R.string.auto_tag_selected_count, count),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .toggleable(value = overwrite, role = Role.Switch, onValueChange = {
                        haptics.tick()
                        overwrite = it
                    })
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text(
                        text = stringResource(R.string.auto_tag_overwrite_title),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface
                    )
                    Text(
                        text = stringResource(R.string.auto_tag_overwrite_summary),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondaryText,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                ClintSwitch(checked = overwrite, onCheckedChange = null)
            }
            KateDialogActions(modifier = Modifier.fillMaxWidth().padding(end = 12.dp, top = 6.dp, bottom = 10.dp)) {
                KateTextButton(
                    label = stringResource(R.string.action_cancel),
                    role = DialogButtonRole.SECONDARY,
                    onClick = onDismiss
                )
                KateTextButton(
                    label = stringResource(R.string.auto_tag_start),
                    role = DialogButtonRole.MAIN,
                    onClick = {
                        haptics.confirm()
                        onStart(overwrite)
                    }
                )
            }
        }
    }
}

@Composable
private fun AutoTagResumeDialog(visible: Boolean, onReview: () -> Unit, onStartOver: () -> Unit, onDismiss: () -> Unit) {
    KateDialog(visible = visible, onDismiss = onDismiss) {
        DialogCard {
            DialogTitle(stringResource(R.string.auto_tag_resume_title))
            DialogBody(stringResource(R.string.auto_tag_resume_message))
            KateDialogActions(modifier = Modifier.fillMaxWidth().padding(end = 12.dp, top = 10.dp, bottom = 10.dp)) {
                KateTextButton(
                    label = stringResource(R.string.auto_tag_resume_discard),
                    role = DialogButtonRole.SECONDARY,
                    onClick = onStartOver
                )
                KateTextButton(
                    label = stringResource(R.string.auto_tag_resume_review),
                    role = DialogButtonRole.MAIN,
                    onClick = onReview
                )
            }
        }
    }
}

@Composable
private fun AutoTagProgressDialog(visible: Boolean) {
    val colors = LocalClintColors.current
    val context = LocalContext.current
    val applying = AutoTagStore.phase == AutoTagPhase.APPLYING
    val total = AutoTagStore.total
    val processed = AutoTagStore.processed.coerceAtMost(total)
    val fraction = if (total > 0) processed / total.toFloat() else 0f
    KateDialog(visible = visible, onDismiss = { AutoTagStore.hidePanel() }) {
        DialogCard {
            DialogTitle(stringResource(if (applying) R.string.auto_tag_applying_title else R.string.auto_tag_matching_title))
            Text(
                text = stringResource(R.string.tag_editor_progress, processed, total),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
            LinearProgressIndicator(
                progress = { fraction },
                color = colors.primary,
                trackColor = colors.divider,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .clip(RoundedCornerShape(50))
            )
            DialogBody(stringResource(R.string.auto_tag_background_hint))
            KateDialogActions(modifier = Modifier.fillMaxWidth().padding(end = 12.dp, top = 10.dp, bottom = 10.dp)) {
                KateTextButton(
                    label = stringResource(R.string.auto_tag_stop),
                    role = DialogButtonRole.DESTRUCTIVE,
                    onClick = { AutoTagStore.requestCancel(context) }
                )
                KateTextButton(
                    label = stringResource(R.string.auto_tag_hide),
                    role = DialogButtonRole.MAIN,
                    onClick = { AutoTagStore.hidePanel() }
                )
            }
        }
    }
}

@Composable
private fun AutoTagResultDialog(visible: Boolean, result: AutoTagResult?) {
    val colors = LocalClintColors.current
    val context = LocalContext.current
    KateDialog(visible = visible, onDismiss = { AutoTagStore.clearResult(context) }) {
        DialogCard {
            DialogTitle(stringResource(R.string.auto_tag_result_title))
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 20.dp)
            ) {
                Text(
                    text = stringResource(R.string.auto_tag_result_updated, result?.applied ?: 0),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface
                )
                if ((result?.failed ?: 0) > 0) {
                    Text(
                        text = stringResource(R.string.auto_tag_result_failed, result?.failed ?: 0),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.colorError
                    )
                }
                if ((result?.coversMissed ?: 0) > 0) {
                    Text(
                        text = stringResource(R.string.auto_tag_result_covers, result?.coversMissed ?: 0),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.secondaryText
                    )
                }
            }
            if ((result?.failed ?: 0) > 0) {
                DialogBody(stringResource(R.string.auto_tag_result_retry_hint), Modifier.padding(top = 10.dp))
            }
            KateDialogActions(modifier = Modifier.fillMaxWidth().padding(end = 12.dp, top = 10.dp, bottom = 10.dp)) {
                KateTextButton(
                    label = stringResource(R.string.auto_tag_done_button),
                    role = DialogButtonRole.MAIN,
                    onClick = { AutoTagStore.clearResult(context) }
                )
            }
        }
    }
}

@Composable
private fun AutoTagReview() {
    val colors = LocalClintColors.current
    val context = LocalContext.current
    val haptics = LocalKateHaptics.current
    val items = AutoTagStore.items
    var choosing by remember { mutableStateOf<Int?>(null) }
    var lastChoosing by remember { mutableIntStateOf(0) }
    var confirmDiscard by remember { mutableStateOf(false) }
    SideEffect { choosing?.let { lastChoosing = it } }
    val actionable = AutoTagStore.actionableCount
    val anyChecked = items.any { it.actionable }
    val hasCandidates = items.any { it.candidates.isNotEmpty() }
    BackHandler { AutoTagStore.hidePanel() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .pointerInput(Unit) { detectTapGestures { } }
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 4.dp)
            ) {
                KateIconButton(onClick = { AutoTagStore.hidePanel() }) {
                    KateIcon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.folder_picker_close),
                        tint = buttonTint(colors.onSurface)
                    )
                }
                Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                    Text(
                        text = stringResource(R.string.auto_tag_review_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.auto_tag_summary, AutoTagStore.matchedCount, AutoTagStore.noMatchCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (hasCandidates) {
                    KateIconButton(onClick = {
                        haptics.click()
                        AutoTagStore.setAllChecked(context, !anyChecked)
                    }) {
                        KateIcon(
                            imageVector = Icons.Filled.SelectAll,
                            contentDescription = stringResource(R.string.selection_select_all),
                            tint = colors.primary
                        )
                    }
                }
                KateIconButton(onClick = { confirmDiscard = true }) {
                    KateIcon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.auto_tag_discard),
                        tint = buttonTint(colors.onSurface)
                    )
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 340.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                if (!hasCandidates) {
                    item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = stringResource(R.string.auto_tag_no_matches),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.secondaryText,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 32.dp)
                        )
                    }
                }
                itemsIndexed(items, key = { _, item -> item.trackId }) { index, item ->
                    AutoTagRow(
                        item = item,
                        onToggle = {
                            haptics.tick()
                            AutoTagStore.toggle(context, index)
                        },
                        onOpen = { choosing = index }
                    )
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text(
                    text = stringResource(if (AutoTagStore.overwrite) R.string.auto_tag_mode_overwrite else R.string.auto_tag_mode_fill),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.secondaryText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth().padding(bottom = 8.dp)
                )
                KateActionButton(
                    label = stringResource(R.string.auto_tag_apply, actionable),
                    icon = Icons.Filled.Check,
                    enabled = actionable > 0,
                    allowIconOnly = false,
                    onClick = {
                        haptics.confirm()
                        AutoTagStore.beginApply(context)
                    },
                    modifier = Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth()
                )
            }
        }
    }
    AutoTagChooseDialog(
        visible = choosing != null,
        index = lastChoosing,
        onDismiss = { choosing = null }
    )
    KateDialog(visible = confirmDiscard, onDismiss = { confirmDiscard = false }) {
        DialogCard {
            DialogTitle(stringResource(R.string.auto_tag_discard_title))
            DialogBody(stringResource(R.string.auto_tag_discard_message))
            KateDialogActions(modifier = Modifier.fillMaxWidth().padding(end = 12.dp, top = 10.dp, bottom = 10.dp)) {
                KateTextButton(
                    label = stringResource(R.string.auto_tag_keep),
                    role = DialogButtonRole.SECONDARY,
                    onClick = { confirmDiscard = false }
                )
                KateTextButton(
                    label = stringResource(R.string.auto_tag_discard),
                    role = DialogButtonRole.DESTRUCTIVE,
                    onClick = {
                        confirmDiscard = false
                        AutoTagStore.discard(context)
                    }
                )
            }
        }
    }
}

@Composable
private fun strengthLabel(score: Int): String = stringResource(
    when {
        score >= AutoTagStore.STRONG_SCORE -> R.string.auto_tag_match_strong
        score >= AutoTagStore.AUTO_CHECK_SCORE -> R.string.auto_tag_match_likely
        else -> R.string.auto_tag_match_weak
    }
)

@Composable
private fun AutoTagRow(item: AutoTagItem, onToggle: () -> Unit, onOpen: () -> Unit) {
    val colors = LocalClintColors.current
    val candidate = item.candidate
    val selectable = item.status == AutoTagStatus.MATCHED || item.status == AutoTagStatus.FAILED
    val shape = RoundedCornerShape(CardCorner)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardBackground)
            .then(if (selectable) Modifier.clickable(onClick = onOpen) else Modifier)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .then(
                    if (selectable) {
                        Modifier.toggleable(value = item.checked, role = Role.Checkbox, onValueChange = { onToggle() })
                    } else {
                        Modifier
                    }
                )
                .padding(start = 6.dp)
                .size(48.dp)
        ) {
            when (item.status) {
                AutoTagStatus.APPLIED -> KateIcon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = stringResource(R.string.auto_tag_applied),
                    tint = colors.primary,
                    modifier = Modifier.size(24.dp)
                )
                AutoTagStatus.NO_MATCH, AutoTagStatus.PENDING -> KateIcon(
                    imageVector = Icons.Outlined.SearchOff,
                    contentDescription = null,
                    tint = colors.secondaryText,
                    modifier = Modifier.size(24.dp)
                )
                else -> KateIcon(
                    imageVector = if (item.checked) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (item.checked) colors.primary else colors.secondaryText,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        RemoteThumb(url = candidate?.match?.thumbUrl, size = 52.dp)
        Column(modifier = Modifier.weight(1f).padding(start = 12.dp, end = 14.dp, top = 10.dp, bottom = 10.dp)) {
            if (candidate != null) {
                Text(
                    text = candidate.match.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = listOf(candidate.match.artist, candidate.match.album).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurface.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(
                        R.string.tag_lookup_now,
                        listOf(item.title, item.artist).filter { it.isNotBlank() }.joinToString(" · ")
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
            } else {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurface.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val status = rowStatus(item, candidate)
            Text(
                text = status.first,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = status.second,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

@Composable
private fun rowStatus(item: AutoTagItem, candidate: AutoTagCandidate?): Pair<String, Color> {
    val colors = LocalClintColors.current
    return when (item.status) {
        AutoTagStatus.APPLIED -> stringResource(
            if (item.coverMissed) R.string.auto_tag_applied_no_cover else R.string.auto_tag_applied
        ) to colors.primary
        AutoTagStatus.FAILED -> stringResource(R.string.auto_tag_failed) to colors.colorError
        AutoTagStatus.MATCHED -> {
            val score = candidate?.score ?: 0
            strengthLabel(score) to (if (score >= AutoTagStore.AUTO_CHECK_SCORE) colors.primary else colors.secondaryText)
        }
        else -> stringResource(R.string.auto_tag_no_match) to colors.secondaryText
    }
}

@Composable
private fun AutoTagChooseDialog(visible: Boolean, index: Int, onDismiss: () -> Unit) {
    val colors = LocalClintColors.current
    val context = LocalContext.current
    val haptics = LocalKateHaptics.current
    val item = AutoTagStore.items.getOrNull(index)
    KateDialog(visible = visible && item != null, onDismiss = onDismiss) {
        if (item != null) {
            DialogCard {
                DialogTitle(stringResource(R.string.auto_tag_choose_title))
                DialogBody(listOf(item.title, item.artist).filter { it.isNotBlank() }.joinToString(" · "))
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                ) {
                    item.candidates.forEachIndexed { position, candidate ->
                        val selected = position == item.chosen
                        val shape = RoundedCornerShape(CardCorner)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(colors.surfaceVariant.copy(alpha = 0.5f))
                                .then(if (selected) Modifier.border(BorderStroke(2.dp, colors.primary), shape) else Modifier)
                                .clickable {
                                    haptics.confirm()
                                    AutoTagStore.choose(context, index, position)
                                    onDismiss()
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            RemoteThumb(url = candidate.match.thumbUrl, size = 48.dp)
                            Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                                Text(
                                    text = candidate.match.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = listOf(candidate.match.artist, candidate.match.album).filter { it.isNotBlank() }.joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurface.copy(alpha = 0.8f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = listOf(
                                        sourceName(candidate.match.source),
                                        candidate.match.year,
                                        if (candidate.match.durationMs > 0) formatDuration(candidate.match.durationMs) else "",
                                        strengthLabel(candidate.score)
                                    ).filter { it.isNotBlank() }.joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (selected) {
                                KateIcon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.padding(start = 8.dp).size(22.dp)
                                )
                            }
                        }
                    }
                }
                KateDialogActions(modifier = Modifier.fillMaxWidth().padding(end = 12.dp, bottom = 10.dp)) {
                    KateTextButton(
                        label = stringResource(R.string.action_cancel),
                        role = DialogButtonRole.SECONDARY,
                        onClick = onDismiss
                    )
                }
            }
        }
    }
}
