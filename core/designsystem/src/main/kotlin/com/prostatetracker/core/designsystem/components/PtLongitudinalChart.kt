package com.prostatetracker.core.designsystem.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.prostatetracker.core.designsystem.theme.PtMotionTokens
import com.prostatetracker.core.designsystem.theme.PtTheme
import com.prostatetracker.core.designsystem.theme.rememberReducedMotion
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Ponto cronológico observado (e série derivada opcional) para o gráfico longitudinal.
 */
@Immutable
data class PtChartPoint(
    val id: String,
    val xLabel: String,
    val observedValue: Float,
    val observedFormatted: String,
    val derivedValue: Float? = null,
    val derivedFormatted: String? = null,
    val subtitle: String? = null,
)

/**
 * Marcador vertical discreto de evento clínico (ex.: início de 5-ARI, troca de laboratório).
 */
@Immutable
data class PtChartClinicalEvent(
    val id: String,
    val pointIndex: Int,
    val label: String,
    val isMethodologicalCaution: Boolean = true,
)

/**
 * Marcador flutuante independente do Indicador Pessoal (`USER-INDICATOR-001`),
 * exibido fora da linha de evolução clínica observada e identificável por toque.
 */
@Immutable
data class PtChartPersonalMarker(
    val examId: String,
    val title: String,
    val variationDetail: String,
    val criterionLabel: String,
)

/**
 * Gráfico Longitudinal nativo em Jetpack Compose Canvas.
 *
 * Regras clínicas e éticas inegociáveis:
 * - Série Observada: linha contínua (`2dp`) em `primary` + marcadores circulares sólidos.
 * - Série Derivada opcional: linha tracejada (`2dp`) em `secondary` (ciano mineral).
 * - Marcadores verticais discretos de eventos clínicos (`1dp` tracejada + marcador superior).
 * - ZERO linha de projeção futura ou extrapolação tumoral além do último ponto observado.
 * - Modo neutro (`isOncologyBlockedMode = true`): suprime qualquer linha de referência de rastreamento.
 * - Acessibilidade TalkBack: `Modifier.semantics { contentDescription = accessibleSummary }`.
 */
@Composable
fun PtLongitudinalChart(
    points: List<PtChartPoint>,
    accessibleSummary: String,
    modifier: Modifier = Modifier,
    events: List<PtChartClinicalEvent> = emptyList(),
    showDerivedSeries: Boolean = false,
    observedSeriesLabel: String = "Observado",
    derivedSeriesLabel: String = "Calculado",
    screeningReferenceLineValue: Float? = null,
    isOncologyBlockedMode: Boolean = false,
    selectedPointId: String? = null,
    onPointSelected: ((PtChartPoint) -> Unit)? = null,
    chartHeight: Dp = 196.dp,
    personalAttentionPointIds: Set<String> = emptySet(),
    personalAttentionMarkers: List<PtChartPersonalMarker> = emptyList(),
    reducedMotionOverride: Boolean? = null,
) {
    val colors = PtTheme.colors
    val isReducedMotion = rememberReducedMotion(reducedMotionOverride)

    val shouldPulseLastPoint = !isReducedMotion && points.isNotEmpty()
    val pulseProgress: Float? = if (shouldPulseLastPoint) {
        val pulseTransition = rememberInfiniteTransition(label = "pt_chart_last_point_pulse")
        val animatedProgress by pulseTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = PtMotionTokens.CHART_LAST_POINT_PULSE_MS,
                    easing = FastOutSlowInEasing,
                ),
                repeatMode = RepeatMode.Restart,
            ),
            label = "pt_chart_last_point_pulse_progress",
        )
        animatedProgress
    } else {
        null
    }

    var internalSelectedId by remember(points) {
        mutableStateOf(selectedPointId ?: points.lastOrNull()?.id)
    }
    var selectedPersonalMarkerExamId by remember(points, personalAttentionMarkers) {
        mutableStateOf<String?>(null)
    }
    val personalMarkersByExamId = remember(personalAttentionMarkers) {
        personalAttentionMarkers.associateBy { it.examId }
    }
    val allPersonalMarkerExamIds = remember(personalAttentionPointIds, personalMarkersByExamId) {
        personalAttentionPointIds + personalMarkersByExamId.keys
    }
    val selectedPersonalMarker = remember(selectedPersonalMarkerExamId, personalMarkersByExamId) {
        selectedPersonalMarkerExamId?.let { personalMarkersByExamId[it] }
    }
    val activeSelectedId = selectedPointId ?: internalSelectedId
    val selectedPoint = remember(points, activeSelectedId) {
        points.firstOrNull { it.id == activeSelectedId } ?: points.lastOrNull()
    }
    val selectedIndex = remember(points, selectedPoint) {
        points.indexOfFirst { it.id == selectedPoint?.id }
    }
    val selectedEvent = remember(events, selectedIndex) {
        events.firstOrNull { it.pointIndex == selectedIndex }
    }

    // Preserva conteúdo anterior durante o recolhimento suave (shrink) para evitar corte abrupto
    var lastNonBlankSubtitle by remember { mutableStateOf<String?>(null) }
    if (!selectedPoint?.subtitle.isNullOrBlank()) {
        lastNonBlankSubtitle = selectedPoint?.subtitle
    }
    var lastSelectedEvent by remember { mutableStateOf<PtChartClinicalEvent?>(null) }
    if (selectedEvent != null) {
        lastSelectedEvent = selectedEvent
    }
    var lastPersonalMarker by remember { mutableStateOf<PtChartPersonalMarker?>(null) }
    if (selectedPersonalMarker != null) {
        lastPersonalMarker = selectedPersonalMarker
    }

    val personalMarkerHaloAlpha by animateFloatAsState(
        targetValue = if (selectedPersonalMarker != null) 0.22f else 0f,
        animationSpec = PtMotionTokens.selectionFloatSpec(isReducedMotion),
        label = "pt_chart_personal_marker_halo",
    )

    // No modo bloqueado oncológico, qualquer linha de referência de rastreamento é estritamente suprimida.
    val effectiveReferenceLine = if (isOncologyBlockedMode) null else screeningReferenceLineValue

    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = PtMotionTokens.cardSizeSpec(isReducedMotion))
            .semantics(mergeDescendants = false) {
                contentDescription = accessibleSummary
            },
        verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.sm),
    ) {
        // Tooltip fixo no topo do gráfico para que o dedo jamais cubra o valor selecionado.
        AnimatedVisibility(
            visible = selectedPoint != null,
            enter = PtMotionTokens.expandFadeEnter(isReducedMotion),
            exit = PtMotionTokens.shrinkFadeExit(isReducedMotion),
        ) {
            if (selectedPoint != null) {
                val tooltipShape = RoundedCornerShape(10.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(tooltipShape)
                        .background(colors.surfaceContainerLow)
                        .border(PtTheme.spacing.borderWidth, colors.outlineVariant, tooltipShape)
                        .animateContentSize(animationSpec = PtMotionTokens.cardSizeSpec(isReducedMotion))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(colors.primary),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = selectedPoint.xLabel,
                                style = PtTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant,
                            )
                            if (showDerivedSeries && selectedPoint.derivedFormatted != null) {
                                Text(
                                    text = selectedPoint.derivedFormatted,
                                    style = PtTheme.typography.monoSmall,
                                    color = colors.secondary,
                                )
                            }
                        }
                        Text(
                            text = selectedPoint.observedFormatted,
                            style = PtTheme.typography.metricMedium,
                            color = colors.onSurface,
                        )
                        AnimatedVisibility(
                            visible = !selectedPoint.subtitle.isNullOrBlank(),
                            enter = PtMotionTokens.expandFadeEnter(isReducedMotion),
                            exit = PtMotionTokens.shrinkFadeExit(isReducedMotion),
                        ) {
                            val subtitleText = selectedPoint.subtitle ?: lastNonBlankSubtitle.orEmpty()
                            if (subtitleText.isNotBlank()) {
                                Text(
                                    text = subtitleText,
                                    style = PtTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        AnimatedVisibility(
                            visible = selectedEvent != null,
                            enter = PtMotionTokens.expandFadeEnter(isReducedMotion),
                            exit = PtMotionTokens.shrinkFadeExit(isReducedMotion),
                        ) {
                            val displayEvent = selectedEvent ?: lastSelectedEvent
                            if (displayEvent != null) {
                                Text(
                                    text = displayEvent.label,
                                    style = PtTheme.typography.labelSmall,
                                    color = if (displayEvent.isMethodologicalCaution) colors.caution else colors.secondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        AnimatedVisibility(
                            visible = selectedPersonalMarker != null,
                            enter = PtMotionTokens.expandFadeEnter(isReducedMotion),
                            exit = PtMotionTokens.shrinkFadeExit(isReducedMotion),
                        ) {
                            val displayMarker = selectedPersonalMarker ?: lastPersonalMarker
                            if (displayMarker != null) {
                                Column {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    val markerBoxShape = RoundedCornerShape(8.dp)
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(markerBoxShape)
                                            .background(colors.primary.copy(alpha = if (colors.isDark) 0.14f else 0.08f))
                                            .border(
                                                PtTheme.spacing.borderWidth,
                                                colors.primary.copy(alpha = 0.35f),
                                                markerBoxShape,
                                            )
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = displayMarker.title,
                                            style = PtTheme.typography.labelMedium,
                                            color = colors.primary,
                                        )
                                        Text(
                                            text = displayMarker.variationDetail,
                                            style = PtTheme.typography.monoSmall,
                                            color = colors.onSurface,
                                        )
                                        Text(
                                            text = displayMarker.criterionLabel,
                                            style = PtTheme.typography.labelSmall,
                                            color = colors.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Área de desenho Compose Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = chartHeight),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(chartHeight)
                    .pointerInput(points, allPersonalMarkerExamIds, effectiveReferenceLine) {
                        detectTapGestures { tapOffset ->
                            if (points.isEmpty()) return@detectTapGestures
                            val horizontalPad = 20.dp.toPx()
                            val topPad = 18.dp.toPx()
                            val bottomPad = 16.dp.toPx()
                            val plotWidth = (size.width - horizontalPad * 2f).coerceAtLeast(1f)
                            val plotHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)

                            val allObservedValues = buildList {
                                points.forEach { add(it.observedValue) }
                                if (effectiveReferenceLine != null) add(effectiveReferenceLine)
                            }
                            val rawMin = allObservedValues.minOrNull() ?: 0f
                            val rawMax = allObservedValues.maxOrNull() ?: 1f
                            val span = (rawMax - rawMin).let { if (it < 0.25f) 1f else it }
                            val yMin = max(0f, rawMin - span * 0.15f)
                            val yMax = rawMax + span * 0.15f
                            val yRange = (yMax - yMin).coerceAtLeast(0.01f)

                            fun xForIdx(index: Int): Float = if (points.size == 1) {
                                size.width / 2f
                            } else {
                                horizontalPad + plotWidth * (index.toFloat() / (points.size - 1).toFloat())
                            }

                            fun yForObs(value: Float): Float {
                                val normalized = ((value - yMin) / yRange).coerceIn(0f, 1f)
                                return topPad + plotHeight * (1f - normalized)
                            }

                            // 1. Verifica primeiro se o toque atingiu algum marcador flutuante do Indicador Pessoal
                            val markerHitRadiusPx = 22.dp.toPx()
                            val markerOffsetPx = 20.dp.toPx()
                            val markerEdgeGuardPx = 6.dp.toPx()
                            val hitMarkerEntry = points.mapIndexedNotNull { idx, pt ->
                                if (pt.id !in allPersonalMarkerExamIds) return@mapIndexedNotNull null
                                val cx = xForIdx(idx)
                                val cy = yForObs(pt.observedValue)
                                val my = if (cy - markerOffsetPx >= topPad + markerEdgeGuardPx) {
                                    cy - markerOffsetPx
                                } else {
                                    (cy + markerOffsetPx).coerceAtMost(topPad + plotHeight - markerEdgeGuardPx)
                                }
                                val dist = hypot(tapOffset.x - cx, tapOffset.y - my)
                                if (dist <= markerHitRadiusPx) pt to dist else null
                            }.minByOrNull { it.second }

                            if (hitMarkerEntry != null) {
                                val chosen = hitMarkerEntry.first
                                selectedPersonalMarkerExamId = if (selectedPersonalMarkerExamId == chosen.id) {
                                    null
                                } else {
                                    chosen.id
                                }
                                internalSelectedId = chosen.id
                                onPointSelected?.invoke(chosen)
                                return@detectTapGestures
                            }

                            // 2. Toque fora do marcador: limpa seleção do marcador e seleciona ponto observado
                            selectedPersonalMarkerExamId = null
                            val closestIndex = points.indices.minByOrNull { idx ->
                                abs(tapOffset.x - xForIdx(idx))
                            } ?: return@detectTapGestures
                            val chosen = points[closestIndex]
                            internalSelectedId = chosen.id
                            onPointSelected?.invoke(chosen)
                        }
                    },
            ) {
                if (points.isEmpty()) return@Canvas

                val horizontalPad = 20.dp.toPx()
                val topPad = 18.dp.toPx()
                val bottomPad = 16.dp.toPx()
                val plotWidth = (size.width - horizontalPad * 2f).coerceAtLeast(1f)
                val plotHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)

                val allObservedValues = buildList {
                    points.forEach { add(it.observedValue) }
                    if (effectiveReferenceLine != null) add(effectiveReferenceLine)
                }
                val rawMin = allObservedValues.minOrNull() ?: 0f
                val rawMax = allObservedValues.maxOrNull() ?: 1f
                val span = (rawMax - rawMin).let { if (it < 0.25f) 1f else it }
                val yMin = max(0f, rawMin - span * 0.15f)
                val yMax = rawMax + span * 0.15f
                val yRange = (yMax - yMin).coerceAtLeast(0.01f)

                fun xForIndex(index: Int): Float = if (points.size == 1) {
                    size.width / 2f
                } else {
                    horizontalPad + plotWidth * (index.toFloat() / (points.size - 1).toFloat())
                }

                fun yForObserved(value: Float): Float {
                    val normalized = ((value - yMin) / yRange).coerceIn(0f, 1f)
                    return topPad + plotHeight * (1f - normalized)
                }

                // 1. Grade horizontal discreta (4 níveis)
                val gridDash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                for (step in 0..3) {
                    val y = topPad + (plotHeight * step / 3f)
                    drawLine(
                        color = colors.outlineVariant,
                        start = Offset(horizontalPad, y),
                        end = Offset(size.width - horizontalPad, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = if (step == 3) null else gridDash,
                    )
                }

                // 2. Linha de referência opcional (suprimida quando isOncologyBlockedMode = true)
                if (effectiveReferenceLine != null) {
                    val refY = yForObserved(effectiveReferenceLine)
                    drawLine(
                        color = colors.outline.copy(alpha = 0.65f),
                        start = Offset(horizontalPad, refY),
                        end = Offset(size.width - horizontalPad, refY),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f)),
                    )
                }

                // 3. Marcadores verticais discretos de eventos clínicos
                val eventDash = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))
                events.forEach { event ->
                    if (event.pointIndex in points.indices) {
                        val ex = xForIndex(event.pointIndex)
                        val eventColor = if (event.isMethodologicalCaution) colors.caution else colors.secondary
                        drawLine(
                            color = eventColor,
                            start = Offset(ex, topPad),
                            end = Offset(ex, topPad + plotHeight),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = eventDash,
                        )
                        val markerSize = 8.dp.toPx()
                        drawRoundRect(
                            color = eventColor,
                            topLeft = Offset(ex - markerSize / 2f, topPad - markerSize / 2f),
                            size = Size(markerSize, markerSize),
                            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                        )
                    }
                }

                // 4. Série Derivada opcional (tracejada em ciano mineral `secondary`)
                // Nunca projeta além do último ponto real existente.
                if (showDerivedSeries) {
                    val derivedPoints = points.mapIndexedNotNull { idx, pt ->
                        pt.derivedValue?.let { idx to it }
                    }
                    if (derivedPoints.size >= 2) {
                        val dMin = derivedPoints.minOf { it.second }
                        val dMax = derivedPoints.maxOf { it.second }
                        val dSpan = (dMax - dMin).let { if (it < 0.1f) 1f else it }
                        val dyMin = dMin - dSpan * 0.15f
                        val dyMax = dMax + dSpan * 0.15f
                        val dyRange = (dyMax - dyMin).coerceAtLeast(0.01f)

                        val derivedPath = Path()
                        derivedPoints.forEachIndexed { i, (ptIdx, value) ->
                            val x = xForIndex(ptIdx)
                            val y = topPad + plotHeight * (1f - ((value - dyMin) / dyRange).coerceIn(0f, 1f))
                            if (i == 0) derivedPath.moveTo(x, y) else derivedPath.lineTo(x, y)
                        }
                        drawPath(
                            path = derivedPath,
                            color = colors.secondary,
                            style = Stroke(
                                width = 2.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                            ),
                        )
                    }
                }

                // 5. Série Observada: curva monotônica suave (Fritsch-Carlson, ZERO overshoot, ZERO projeção futura)
                val observedOffsets = points.mapIndexed { idx, point ->
                    Offset(xForIndex(idx), yForObserved(point.observedValue))
                }
                if (observedOffsets.size >= 2) {
                    val observedPath = buildMonotoneCubicPath(observedOffsets)
                    val baselineY = topPad + plotHeight
                    val areaPath = Path().apply {
                        addPath(observedPath)
                        lineTo(observedOffsets.last().x, baselineY)
                        lineTo(observedOffsets.first().x, baselineY)
                        close()
                    }
                    drawPath(
                        path = areaPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                colors.primary.copy(alpha = if (colors.isDark) 0.24f else 0.16f),
                                Color.Transparent,
                            ),
                            startY = topPad,
                            endY = baselineY,
                        ),
                    )
                    drawPath(
                        path = observedPath,
                        color = colors.primary,
                        style = Stroke(
                            width = 2.5.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }

                val personalGuideDash = PathEffect.dashPathEffect(floatArrayOf(3f, 3f))
                val markerOffsetPx = 20.dp.toPx()
                val markerEdgeGuardPx = 6.dp.toPx()

                points.forEachIndexed { idx, point ->
                    val center = observedOffsets[idx]
                    val isSelected = point.id == activeSelectedId
                    val isLastObserved = idx == points.lastIndex
                    val hasPersonalAttention = point.id in allPersonalMarkerExamIds

                    // Microanimação de pulso sutil exclusivamente no último ponto observado
                    if (isLastObserved && pulseProgress != null) {
                        val pulseRadius = (6f + 12f * pulseProgress).dp.toPx()
                        val pulseAlpha = 0.36f * (1f - pulseProgress)
                        drawCircle(
                            color = colors.primary.copy(alpha = pulseAlpha),
                            radius = pulseRadius,
                            center = center,
                        )
                    }

                    if (isSelected) {
                        drawCircle(
                            color = colors.primary.copy(alpha = 0.18f),
                            radius = 12.dp.toPx(),
                            center = center,
                        )
                        drawCircle(
                            color = colors.primary,
                            radius = 5.dp.toPx(),
                            center = center,
                        )
                        drawCircle(
                            color = colors.surfaceContainer,
                            radius = 2.dp.toPx(),
                            center = center,
                        )
                    } else {
                        val radius = 4.dp.toPx()
                        drawCircle(
                            color = colors.surfaceContainer,
                            radius = radius,
                            center = center,
                        )
                        drawCircle(
                            color = colors.primary,
                            radius = radius,
                            center = center,
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }

                    // Marcador flutuante independente do Indicador Pessoal (USER-INDICATOR-001),
                    // nunca conectado à linha principal de evolução do PSA.
                    if (hasPersonalAttention) {
                        val markerY = if (center.y - markerOffsetPx >= topPad + markerEdgeGuardPx) {
                            center.y - markerOffsetPx
                        } else {
                            (center.y + markerOffsetPx).coerceAtMost(topPad + plotHeight - markerEdgeGuardPx)
                        }
                        val markerCenter = Offset(center.x, markerY)

                        drawLine(
                            color = colors.primary.copy(alpha = 0.45f),
                            start = center,
                            end = markerCenter,
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = personalGuideDash,
                        )

                        if (selectedPersonalMarkerExamId == point.id && personalMarkerHaloAlpha > 0f) {
                            drawCircle(
                                color = colors.primary.copy(alpha = personalMarkerHaloAlpha),
                                radius = 8.dp.toPx(),
                                center = markerCenter,
                            )
                        }

                        val markerRadius = 3.8.dp.toPx()
                        drawCircle(
                            color = colors.primary,
                            radius = markerRadius,
                            center = markerCenter,
                        )
                        drawCircle(
                            color = colors.surfaceContainer,
                            radius = markerRadius,
                            center = markerCenter,
                            style = Stroke(width = 1.2.dp.toPx()),
                        )
                    }
                }
            }
        }

        // Eixo X tabular compacto (primeira, intermediária se houver, e última data)
        if (points.isNotEmpty()) {
            val labelIndices = when {
                points.size == 1 -> listOf(0)
                points.size == 2 -> listOf(0, 1)
                else -> listOf(0, min(points.size / 2, points.lastIndex), points.lastIndex)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                labelIndices.forEach { idx ->
                    Text(
                        text = points[idx].xLabel,
                        style = PtTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }

        // Legenda acessível (independência de cor: traço + rótulo textual explícito)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.base),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.xs),
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(colors.primary),
                )
                Text(
                    text = observedSeriesLabel,
                    style = PtTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
            }
            if (showDerivedSeries) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.xs),
                ) {
                    Box(
                        modifier = Modifier
                            .width(14.dp)
                            .height(2.dp)
                            .background(colors.secondary),
                    )
                    Text(
                        text = derivedSeriesLabel,
                        style = PtTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * Constrói uma curva cúbica monotônica (Fritsch-Carlson) passando exatamente por todos os
 * pontos observados, sem ultrapassar (overshoot) valores máximos ou mínimos locais e sem
 * qualquer projeção além do último ponto.
 */
private fun buildMonotoneCubicPath(points: List<Offset>): Path {
    val path = Path()
    if (points.isEmpty()) return path
    path.moveTo(points[0].x, points[0].y)
    if (points.size == 1) return path
    if (points.size == 2) {
        path.lineTo(points[1].x, points[1].y)
        return path
    }

    val n = points.size
    val secants = FloatArray(n - 1)
    for (i in 0 until n - 1) {
        val dx = points[i + 1].x - points[i].x
        secants[i] = if (abs(dx) < 1e-4f) 0f else (points[i + 1].y - points[i].y) / dx
    }

    val tangents = FloatArray(n)
    tangents[0] = secants[0]
    tangents[n - 1] = secants[n - 2]
    for (i in 1 until n - 1) {
        val prev = secants[i - 1]
        val next = secants[i]
        tangents[i] = if (prev * next <= 0f) 0f else (prev + next) * 0.5f
    }

    // Clamping Fritsch-Carlson para monotonicidade estrita (zero overshoot)
    for (i in 0 until n - 1) {
        val d = secants[i]
        if (abs(d) < 1e-5f) {
            tangents[i] = 0f
            tangents[i + 1] = 0f
        } else {
            val alpha = tangents[i] / d
            val beta = tangents[i + 1] / d
            val sqNorm = alpha * alpha + beta * beta
            if (sqNorm > 9f) {
                val tau = 3f / sqrt(sqNorm)
                tangents[i] = tau * alpha * d
                tangents[i + 1] = tau * beta * d
            }
        }
    }

    for (i in 0 until n - 1) {
        val p0 = points[i]
        val p1 = points[i + 1]
        val dx = (p1.x - p0.x) / 3f
        val c1x = p0.x + dx
        val c1y = p0.y + tangents[i] * dx
        val c2x = p1.x - dx
        val c2y = p1.y - tangents[i + 1] * dx
        path.cubicTo(c1x, c1y, c2x, c2y, p1.x, p1.y)
    }

    return path
}
