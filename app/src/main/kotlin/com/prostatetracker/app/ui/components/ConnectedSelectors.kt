package com.prostatetracker.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.prostatetracker.core.designsystem.theme.PtMotionTokens
import com.prostatetracker.core.designsystem.theme.PtTheme
import com.prostatetracker.core.designsystem.theme.rememberReducedMotion

/**
 * Seletor segmentado conectado sem bordas e sem ícones (seleção única),
 * com gap de `2dp`, cantos externos de `12dp` e internos de `4dp`,
 * preenchimento tonal e alvos mínimos de `48dp`.
 */
@Composable
fun <T> ConnectedSplitSelector(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    columnsPerRow: Int = options.size,
) {
    if (options.isEmpty()) return

    val colors = PtTheme.colors
    val isReducedMotion = rememberReducedMotion()
    val outerRadius = 12.dp
    val innerRadius = 4.dp
    val unselectedBg = if (colors.isDark) colors.surfaceContainerHigh else colors.surfaceContainerLow
    val safeColumns = columnsPerRow.coerceAtLeast(1)
    val rows = options.chunked(safeColumns)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        rows.forEachIndexed { rowIndex, rowOptions ->
            val isFirstRow = rowIndex == 0
            val isLastRow = rowIndex == rows.lastIndex

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                rowOptions.forEachIndexed { colIndex, (value, label) ->
                    val isSelected = selected == value
                    val isFirstCol = colIndex == 0
                    val isLastCol = colIndex == rowOptions.lastIndex
                    val segmentShape = RoundedCornerShape(
                        topStart = if (isFirstRow && isFirstCol) outerRadius else innerRadius,
                        topEnd = if (isFirstRow && isLastCol) outerRadius else innerRadius,
                        bottomStart = if (isLastRow && isFirstCol) outerRadius else innerRadius,
                        bottomEnd = if (isLastRow && isLastCol) outerRadius else innerRadius,
                    )
                    val bgColor by animateColorAsState(
                        targetValue = if (isSelected) colors.primaryContainer else unselectedBg,
                        animationSpec = PtMotionTokens.controlColorSpec(isReducedMotion),
                        label = "connected_split_bg_${rowIndex}_${colIndex}",
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (isSelected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                        animationSpec = PtMotionTokens.controlColorSpec(isReducedMotion),
                        label = "connected_split_fg_${rowIndex}_${colIndex}",
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .defaultMinSize(minHeight = PtTheme.spacing.minTouchTarget)
                            .clip(segmentShape)
                            .background(bgColor)
                            .clickable(role = Role.RadioButton, onClick = { onSelect(value) })
                            .semantics(mergeDescendants = true) { this.selected = isSelected }
                            .padding(horizontal = PtTheme.spacing.sm, vertical = PtTheme.spacing.sm),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = PtTheme.typography.labelMedium,
                            color = contentColor,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}
