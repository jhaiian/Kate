package com.jhaiian.kate.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.jhaiian.kate.ui.theme.GlassPreferences
import com.jhaiian.kate.ui.theme.LocalClintColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KateBottomSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState,
    contentWindowInsets: @Composable () -> WindowInsets = { BottomSheetDefaults.windowInsets },
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalClintColors.current
    val glass = rememberGlass(GlassPreferences.SURFACE_DIALOGS)
    val shape = BottomSheetDefaults.ExpandedShape
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = shape,
        containerColor = if (glass != null) Color.Transparent else colors.cardBackground,
        dragHandle = if (glass != null) null else ({ BottomSheetDefaults.DragHandle() }),
        contentWindowInsets = if (glass != null) ({ WindowInsets(0) }) else contentWindowInsets
    ) {
        ProvideSeparateWindowGlass {
            if (glass == null) {
                content()
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glassPanel(glass, shape, colors.cardBackground)
                        .windowInsetsPadding(contentWindowInsets())
                ) {
                    BottomSheetDefaults.DragHandle(modifier = Modifier.align(Alignment.CenterHorizontally))
                    content()
                }
            }
        }
    }
}
