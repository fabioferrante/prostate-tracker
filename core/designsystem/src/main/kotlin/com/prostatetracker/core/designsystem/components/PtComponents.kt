package com.prostatetracker.core.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MedicalInformation
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.prostatetracker.core.designsystem.theme.PtMotionTokens
import com.prostatetracker.core.designsystem.theme.PtTheme
import com.prostatetracker.core.designsystem.theme.rememberReducedMotion

enum class PtCardVariant {
    PRIMARY,
    SECONDARY,
    ELEVATED_HIGH,
}

/**
 * Contêiner estruturado oficial do Prostate Tracker:
 * raio `12dp`, separação tonal + borda `1dp` em `outlineVariant`, elevação sutil (`1dp`)
 * apenas no Modo Claro e `0dp` no Modo Escuro, e nunca altura fixa que corte texto em `fontScale 200%`.
 */
@Composable
fun PtCard(
    modifier: Modifier = Modifier,
    variant: PtCardVariant = PtCardVariant.PRIMARY,
    contentPadding: PaddingValues = PaddingValues(PtTheme.spacing.base),
    animateSize: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = PtTheme.colors
    val isReducedMotion = if (animateSize) rememberReducedMotion() else true
    val containerColor = when (variant) {
        PtCardVariant.PRIMARY -> colors.surfaceContainer
        PtCardVariant.SECONDARY -> colors.surfaceContainerLow
        PtCardVariant.ELEVATED_HIGH -> colors.surfaceContainerHigh
    }
    val shape = PtTheme.shapes.medium
    val lightShadowColor = Color(0xFF1E1B3A).copy(alpha = 0.08f)
    val shadowModifier = if (!colors.isDark && (variant == PtCardVariant.PRIMARY || variant == PtCardVariant.ELEVATED_HIGH)) {
        Modifier.shadow(
            elevation = if (variant == PtCardVariant.ELEVATED_HIGH) 3.dp else 2.dp,
            shape = shape,
            ambientColor = lightShadowColor,
            spotColor = lightShadowColor,
        )
    } else {
        Modifier
    }
    val borderColor = if (variant == PtCardVariant.ELEVATED_HIGH) {
        colors.primary.copy(alpha = if (colors.isDark) 0.28f else 0.18f)
    } else {
        colors.outlineVariant
    }
    val border = BorderStroke(PtTheme.spacing.borderWidth, borderColor)
    val elevatedBrush = if (variant == PtCardVariant.ELEVATED_HIGH) {
        Brush.verticalGradient(
            colors = if (colors.isDark) {
                listOf(Color(0xFF242A3D), Color(0xFF191D29))
            } else {
                listOf(Color(0xFFFFFFFF), Color(0xFFF6F3FF))
            },
        )
    } else {
        null
    }
    val contentBackgroundModifier = if (elevatedBrush != null) {
        Modifier.background(elevatedBrush)
    } else {
        Modifier
    }
    val columnModifier = if (animateSize) {
        contentBackgroundModifier
            .animateContentSize(animationSpec = PtMotionTokens.cardSizeSpec(isReducedMotion))
            .padding(contentPadding)
    } else {
        contentBackgroundModifier.padding(contentPadding)
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier
                .then(shadowModifier)
                .defaultMinSize(minHeight = PtTheme.spacing.minTouchTarget),
            shape = shape,
            color = containerColor,
            contentColor = colors.onSurface,
            border = border,
            shadowElevation = 0.dp,
        ) {
            Column(
                modifier = columnModifier,
                content = content,
            )
        }
    } else {
        Surface(
            modifier = modifier.then(shadowModifier),
            shape = shape,
            color = containerColor,
            contentColor = colors.onSurface,
            border = border,
            shadowElevation = 0.dp,
        ) {
            Column(
                modifier = columnModifier,
                content = content,
            )
        }
    }
}

/**
 * CTA primário com alvo mínimo garantido de `48dp x 48dp`, raio `10dp` e estado opcional de carregamento.
 */
@Composable
fun PtPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    isLoading: Boolean = false,
) {
    val colors = PtTheme.colors
    val effectiveEnabled = enabled && !isLoading
    Button(
        onClick = onClick,
        enabled = effectiveEnabled,
        modifier = modifier.defaultMinSize(
            minWidth = PtTheme.spacing.minTouchTarget,
            minHeight = PtTheme.spacing.minTouchTarget,
        ),
        shape = RoundedCornerShape(10.dp),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = if (colors.isDark) 0.dp else 2.dp,
            pressedElevation = 0.dp,
            focusedElevation = if (colors.isDark) 0.dp else 2.dp,
            hoveredElevation = if (colors.isDark) 0.dp else 3.dp,
            disabledElevation = 0.dp,
        ),
        contentPadding = PaddingValues(
            horizontal = PtTheme.spacing.lg,
            vertical = PtTheme.spacing.md,
        ),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.primary,
            contentColor = colors.onPrimary,
            disabledContainerColor = colors.primary.copy(alpha = 0.38f),
            disabledContentColor = colors.onPrimary.copy(alpha = 0.65f),
        ),
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = colors.onPrimary.copy(alpha = 0.85f),
            )
            Spacer(modifier = Modifier.width(PtTheme.spacing.sm))
        } else if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(PtTheme.spacing.sm))
        }
        Text(
            text = text,
            style = PtTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Botão secundário tonal com borda `1dp`, raio `8dp` e alvo mínimo `48dp x 48dp`.
 */
@Composable
fun PtSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
) {
    val colors = PtTheme.colors
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.defaultMinSize(
            minWidth = PtTheme.spacing.minTouchTarget,
            minHeight = PtTheme.spacing.minTouchTarget,
        ),
        shape = PtTheme.shapes.small,
        border = BorderStroke(
            width = PtTheme.spacing.borderWidth,
            color = if (enabled) colors.outlineVariant else colors.outlineVariant.copy(alpha = 0.38f),
        ),
        contentPadding = PaddingValues(
            horizontal = PtTheme.spacing.lg,
            vertical = PtTheme.spacing.md,
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = colors.surfaceContainerHigh,
            contentColor = colors.onSurface,
            disabledContainerColor = colors.surfaceContainerHigh.copy(alpha = 0.38f),
            disabledContentColor = colors.onSurface.copy(alpha = 0.38f),
        ),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(PtTheme.spacing.sm))
        }
        Text(
            text = text,
            style = PtTheme.typography.labelLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Botão de ação textual discreto com alvo mínimo de toque `48dp x 48dp`.
 */
@Composable
fun PtTextActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    subtleSurface: Boolean = false,
) {
    val colors = PtTheme.colors
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.defaultMinSize(
            minWidth = PtTheme.spacing.minTouchTarget,
            minHeight = PtTheme.spacing.minTouchTarget,
        ),
        shape = PtTheme.shapes.small,
        border = if (subtleSurface) {
            BorderStroke(
                width = PtTheme.spacing.borderWidth,
                color = colors.outlineVariant.copy(alpha = 0.35f),
            )
        } else {
            null
        },
        contentPadding = PaddingValues(
            horizontal = PtTheme.spacing.md,
            vertical = PtTheme.spacing.sm,
        ),
        colors = ButtonDefaults.textButtonColors(
            containerColor = if (subtleSurface) {
                colors.surfaceContainerHigh.copy(alpha = 0.42f)
            } else {
                Color.Transparent
            },
            contentColor = colors.primary,
            disabledContainerColor = if (subtleSurface) {
                colors.surfaceContainerHigh.copy(alpha = 0.22f)
            } else {
                Color.Transparent
            },
            disabledContentColor = colors.onSurfaceVariant.copy(alpha = 0.38f),
        ),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(PtTheme.spacing.xs))
        }
        Text(
            text = text,
            style = PtTheme.typography.labelLarge,
        )
    }
}

/**
 * Botão destrutivo tonal discreto (`errorContainer` / `error` com borda sutil `error.copy(alpha = 0.35f)`),
 * alvo mínimo garantido `>= 48dp x 48dp`.
 * Uso estritamente reservado a ações destrutivas (ex.: excluir exame ou apagar cofre local) — nunca para gravidade clínica.
 */
@Composable
fun PtDestructiveButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    isLoading: Boolean = false,
) {
    val colors = PtTheme.colors
    val effectiveEnabled = enabled && !isLoading
    OutlinedButton(
        onClick = onClick,
        enabled = effectiveEnabled,
        modifier = modifier.defaultMinSize(
            minWidth = PtTheme.spacing.minTouchTarget,
            minHeight = PtTheme.spacing.minTouchTarget,
        ),
        shape = PtTheme.shapes.small,
        border = BorderStroke(
            width = PtTheme.spacing.borderWidth,
            color = if (effectiveEnabled) {
                colors.error.copy(alpha = 0.35f)
            } else {
                colors.error.copy(alpha = 0.18f)
            },
        ),
        contentPadding = PaddingValues(
            horizontal = PtTheme.spacing.lg,
            vertical = PtTheme.spacing.md,
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = colors.errorContainer,
            contentColor = colors.error,
            disabledContainerColor = colors.errorContainer.copy(alpha = 0.45f),
            disabledContentColor = colors.error.copy(alpha = 0.45f),
        ),
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = colors.error.copy(alpha = 0.85f),
            )
            Spacer(modifier = Modifier.width(PtTheme.spacing.sm))
        } else if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(PtTheme.spacing.sm))
        }
        Text(
            text = text,
            style = PtTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Botão de ícone compacto com superfície tonal opcional, alvo mínimo garantido de `48dp x 48dp`
 * e `contentDescription` obrigatório para TalkBack.
 */
@Composable
fun PtIconActionButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tonal: Boolean = false,
    accent: Boolean = false,
    tint: Color = Color.Unspecified,
) {
    val colors = PtTheme.colors
    val resolvedTint = when {
        tint != Color.Unspecified -> if (enabled) tint else tint.copy(alpha = 0.38f)
        accent -> if (enabled) colors.onPrimary else colors.onPrimary.copy(alpha = 0.6f)
        enabled -> colors.onSurface
        else -> colors.onSurfaceVariant.copy(alpha = 0.38f)
    }
    val visualModifier = when {
        accent -> Modifier
            .size(40.dp)
            .clip(PtTheme.shapes.small)
            .background(
                if (enabled) colors.primary else colors.primary.copy(alpha = 0.38f),
            )
        tonal -> Modifier
            .size(40.dp)
            .clip(PtTheme.shapes.small)
            .background(
                if (enabled) colors.surfaceContainerHigh else colors.surfaceContainerHigh.copy(alpha = 0.45f),
            )
            .border(
                width = PtTheme.spacing.borderWidth,
                color = if (enabled) colors.outlineVariant else colors.outlineVariant.copy(alpha = 0.38f),
                shape = PtTheme.shapes.small,
            )
        else -> Modifier
            .size(40.dp)
            .clip(CircleShape)
    }

    Box(
        modifier = modifier
            .defaultMinSize(
                minWidth = PtTheme.spacing.minTouchTarget,
                minHeight = PtTheme.spacing.minTouchTarget,
            )
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) {
                this.contentDescription = contentDescription
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = visualModifier,
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = resolvedTint,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

enum class PtDataOrigin {
    OBSERVED,
    CALCULATED,
}

/**
 * Badge que distingue visualmente (ícone + superfície + cor) e textualmente
 * dados **Observados** (Camada 1) de indicadores **Calculados/Derivados** (Camada 2).
 */
@Composable
fun PtDataOriginBadge(
    origin: PtDataOrigin,
    modifier: Modifier = Modifier,
    label: String = when (origin) {
        PtDataOrigin.OBSERVED -> "Observado"
        PtDataOrigin.CALCULATED -> "Calculado"
    },
) {
    val colors = PtTheme.colors
    val containerColor = when (origin) {
        PtDataOrigin.OBSERVED -> colors.primaryContainer
        PtDataOrigin.CALCULATED -> colors.secondaryContainer
    }
    val contentColor = when (origin) {
        PtDataOrigin.OBSERVED -> colors.onPrimaryContainer
        PtDataOrigin.CALCULATED -> colors.onSecondaryContainer
    }
    val icon = when (origin) {
        PtDataOrigin.OBSERVED -> Icons.Outlined.Science
        PtDataOrigin.CALCULATED -> Icons.Outlined.Calculate
    }

    Row(
        modifier = modifier
            .clip(PtTheme.shapes.extraSmall)
            .background(containerColor)
            .border(PtTheme.spacing.borderWidth, colors.outlineVariant, PtTheme.shapes.extraSmall)
            .padding(horizontal = PtTheme.spacing.sm, vertical = PtTheme.spacing.xs)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.xs),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            style = PtTheme.typography.monoSmall,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

enum class PtBannerVariant {
    INFO,
    CAUTION,
    ONCOLOGY_BLOCKED,
    ERROR,
}

/**
 * Banner clínico contextual (`12dp`, borda `1dp`).
 * Respeita rigorosamente a política anti-semáforo oncológico:
 * - `INFO`: ciano mineral neutro (`secondaryContainer`).
 * - `CAUTION`: âmbar exclusivo para avisos metodológicos/preparo (`cautionContainer`).
 * - `ONCOLOGY_BLOCKED`: neutro e informativo (`primaryContainer`), sem vermelho alarmista.
 * - `ERROR`: exclusivo para falhas técnicas (ex.: erro de sincronização).
 */
@Composable
fun PtClinicalBanner(
    variant: PtBannerVariant,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
) {
    val colors = PtTheme.colors
    val (containerColor, contentColor, icon) = when (variant) {
        PtBannerVariant.INFO -> Triple(
            colors.secondaryContainer,
            colors.onSecondaryContainer,
            Icons.Outlined.Info,
        )
        PtBannerVariant.CAUTION -> Triple(
            colors.cautionContainer,
            colors.onCautionContainer,
            Icons.Outlined.WarningAmber,
        )
        PtBannerVariant.ONCOLOGY_BLOCKED -> Triple(
            colors.primaryContainer,
            colors.onPrimaryContainer,
            Icons.Outlined.MedicalInformation,
        )
        PtBannerVariant.ERROR -> Triple(
            colors.errorContainer,
            colors.onErrorContainer,
            Icons.Outlined.ErrorOutline,
        )
    }
    val accentColor = when (variant) {
        PtBannerVariant.ERROR -> colors.error
        PtBannerVariant.CAUTION -> colors.caution
        PtBannerVariant.ONCOLOGY_BLOCKED -> colors.primary
        PtBannerVariant.INFO -> colors.secondary
    }
    val borderColor = when (variant) {
        PtBannerVariant.ERROR -> colors.error.copy(alpha = if (colors.isDark) 0.55f else 0.35f)
        PtBannerVariant.CAUTION -> colors.caution.copy(alpha = if (colors.isDark) 0.55f else 0.35f)
        PtBannerVariant.ONCOLOGY_BLOCKED -> colors.primary.copy(alpha = if (colors.isDark) 0.55f else 0.32f)
        PtBannerVariant.INFO -> colors.outlineVariant
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                liveRegion = LiveRegionMode.Polite
            },
        shape = PtTheme.shapes.medium,
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(PtTheme.spacing.borderWidth, borderColor),
    ) {
        Column(
            modifier = Modifier
                .drawWithContent {
                    drawContent()
                    drawRect(
                        color = accentColor,
                        topLeft = Offset.Zero,
                        size = Size(3.dp.toPx(), size.height),
                    )
                }
                .padding(
                    start = PtTheme.spacing.base + 3.dp,
                    top = PtTheme.spacing.base,
                    end = PtTheme.spacing.base,
                    bottom = PtTheme.spacing.base,
                ),
            verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.sm),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.md),
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = if (colors.isDark) 0.22f else 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.xs),
                ) {
                    Text(
                        text = title,
                        style = PtTheme.typography.titleLarge,
                        color = contentColor,
                    )
                    Text(
                        text = description,
                        style = PtTheme.typography.bodyMedium,
                        color = contentColor,
                    )
                }
            }
            if (actionLabel != null && onActionClick != null) {
                PtSecondaryButton(
                    text = actionLabel,
                    onClick = onActionClick,
                )
            }
        }
    }
}

sealed interface PtSyncState {
    data class Synced(val timeLabel: String) : PtSyncState
    data object Syncing : PtSyncState
    data object Offline : PtSyncState
    data object Error : PtSyncState
}

/**
 * Chip compacto de status de sincronização no cabeçalho.
 * Expande área clicável para `>= 48dp` quando `onClick` é fornecido.
 */
@Composable
fun PtSyncBadge(
    state: PtSyncState,
    modifier: Modifier = Modifier,
    syncedLabel: String = "Sincronizado",
    syncingLabel: String = "Sincronizando…",
    offlineLabel: String = "Offline",
    errorLabel: String = "Erro de sync",
    onClick: (() -> Unit)? = null,
) {
    val colors = PtTheme.colors
    val isReducedMotion = rememberReducedMotion()
    val targetBorderColor = when (state) {
        PtSyncState.Error -> colors.error
        else -> colors.outlineVariant
    }
    val targetTextColor = when (state) {
        is PtSyncState.Synced -> colors.secondary
        PtSyncState.Syncing -> colors.primary
        PtSyncState.Offline -> colors.onSurfaceVariant
        PtSyncState.Error -> colors.error
    }
    val borderColor by animateColorAsState(
        targetValue = targetBorderColor,
        animationSpec = PtMotionTokens.selectionColorSpec(isReducedMotion),
        label = "pt_sync_badge_border",
    )
    val textColor by animateColorAsState(
        targetValue = targetTextColor,
        animationSpec = PtMotionTokens.selectionColorSpec(isReducedMotion),
        label = "pt_sync_badge_text",
    )
    val text = when (state) {
        is PtSyncState.Synced -> if (state.timeLabel.isNotBlank()) state.timeLabel else syncedLabel
        PtSyncState.Syncing -> syncingLabel
        PtSyncState.Offline -> offlineLabel
        PtSyncState.Error -> errorLabel
    }
    val accessibilityText = when (state) {
        is PtSyncState.Synced -> "$syncedLabel ${state.timeLabel}".trim()
        PtSyncState.Syncing -> syncingLabel
        PtSyncState.Offline -> offlineLabel
        PtSyncState.Error -> errorLabel
    }

    val containerModifier = modifier
        .then(
            if (onClick != null) {
                Modifier
                    .defaultMinSize(
                        minWidth = PtTheme.spacing.minTouchTarget,
                        minHeight = PtTheme.spacing.minTouchTarget,
                    )
                    .clickable(role = Role.Button, onClick = onClick)
            } else {
                Modifier
            },
        )
        .semantics(mergeDescendants = true) {
            contentDescription = accessibilityText
            liveRegion = LiveRegionMode.Polite
        }

    Box(
        modifier = containerModifier,
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = 32.dp)
                .clip(PtTheme.shapes.full)
                .background(colors.surfaceContainerLow)
                .border(PtTheme.spacing.borderWidth, borderColor, PtTheme.shapes.full)
                .animateContentSize(animationSpec = PtMotionTokens.cardSizeSpec(isReducedMotion))
                .padding(horizontal = PtTheme.spacing.md, vertical = PtTheme.spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.xs),
        ) {
            when (state) {
                is PtSyncState.Synced -> Icon(
                    imageVector = Icons.Outlined.CloudDone,
                    contentDescription = null,
                    tint = colors.secondary,
                    modifier = Modifier.size(16.dp),
                )
                PtSyncState.Syncing -> CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = colors.primary,
                )
                PtSyncState.Offline -> Icon(
                    imageVector = Icons.Outlined.CloudOff,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                PtSyncState.Error -> Icon(
                    imageVector = Icons.Outlined.CloudOff,
                    contentDescription = null,
                    tint = colors.error,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = text,
                style = PtTheme.typography.labelSmall,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

enum class PtDockDestination {
    DASHBOARD,
    HISTORY,
    AGENDA,
    SETTINGS,
}

/**
 * Dock Arquitetônico proprietário de 4 destinos (`Resumo`, `Histórico`, `Agenda`, `Ajustes` — `D-B1` Opção A).
 * - Sem pílulas largas do Material 3.
 * - Indicador superior fino de `2dp` em `primary` no destino ativo.
 * - Badge numérico discreto (sem vermelho) na aba Agenda quando `agendaBadgeCount > 0`.
 * - `navigationBarsPadding()` obrigatório e alvos >= `48dp`.
 */
@Composable
fun PtArchitecturalDock(
    selectedDestination: PtDockDestination,
    onSelectDestination: (PtDockDestination) -> Unit,
    modifier: Modifier = Modifier,
    dashboardLabel: String = "Resumo",
    historyLabel: String = "Histórico",
    agendaLabel: String = "Agenda",
    settingsLabel: String = "Ajustes",
    agendaBadgeCount: Int = 0,
) {
    val colors = PtTheme.colors
    val isReducedMotion = rememberReducedMotion()
    val items = listOf(
        Triple(PtDockDestination.DASHBOARD, dashboardLabel, Pair(Icons.Filled.Dashboard, Icons.Outlined.Dashboard)),
        Triple(PtDockDestination.HISTORY, historyLabel, Pair(Icons.Filled.History, Icons.Outlined.History)),
        Triple(PtDockDestination.AGENDA, agendaLabel, Pair(Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth)),
        Triple(PtDockDestination.SETTINGS, settingsLabel, Pair(Icons.Filled.Settings, Icons.Outlined.Settings)),
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(if (colors.isDark) colors.surfaceContainer else Color(0xFFFFFFFF))
            .navigationBarsPadding(),
    ) {
        HorizontalDivider(
            thickness = PtTheme.spacing.borderWidth,
            color = colors.outlineVariant,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = PtTheme.spacing.dockMinHeight),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { (destination, label, icons) ->
                val isSelected = destination == selectedDestination
                val itemColor by animateColorAsState(
                    targetValue = if (isSelected) colors.primary else colors.onSurfaceVariant,
                    animationSpec = PtMotionTokens.selectionColorSpec(isReducedMotion),
                    label = "pt_dock_item_color_${destination.name}",
                )
                val pillBgColor by animateColorAsState(
                    targetValue = if (isSelected) colors.primaryContainer else Color.Transparent,
                    animationSpec = PtMotionTokens.selectionColorSpec(isReducedMotion),
                    label = "pt_dock_pill_bg_${destination.name}",
                )
                val indicatorFraction by animateFloatAsState(
                    targetValue = if (isSelected) 0.46f else 0f,
                    animationSpec = PtMotionTokens.selectionFloatSpec(isReducedMotion),
                    label = "pt_dock_indicator_${destination.name}",
                )
                val icon = if (isSelected) icons.first else icons.second
                val badgeCount = if (destination == PtDockDestination.AGENDA) agendaBadgeCount else 0

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(
                            minWidth = PtTheme.spacing.minTouchTarget,
                            minHeight = PtTheme.spacing.dockMinHeight,
                        )
                        .clickable(
                            role = Role.Tab,
                            onClick = { onSelectDestination(destination) },
                        )
                        .semantics(mergeDescendants = true) {
                            selected = isSelected
                            contentDescription = if (badgeCount > 0) "$label ($badgeCount)" else label
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(indicatorFraction)
                            .height(2.dp)
                            .clip(RoundedCornerShape(bottomStart = 2.dp, bottomEnd = 2.dp))
                            .background(if (indicatorFraction > 0.01f) colors.primary else Color.Transparent),
                    )
                    Column(
                        modifier = Modifier
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 48.dp, height = 28.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(pillBgColor),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = itemColor,
                                modifier = Modifier.size(21.dp),
                            )
                            if (badgeCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 1.dp, end = 4.dp)
                                        .defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
                                        .clip(CircleShape)
                                        .background(colors.primary)
                                        .padding(horizontal = 4.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (badgeCount > 9) "9+" else badgeCount.toString(),
                                        style = PtTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = colors.onPrimary,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = label,
                            style = PtTheme.typography.labelSmall.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = itemColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Placeholder estrutural (skeleton) alinhado ao grid tabular.
 * Usa pulso suave `0.4f -> 0.8f` em `900ms`, desligado automaticamente quando
 * animações do sistema estiverem reduzidas (`ANIMATOR_DURATION_SCALE == 0f`).
 */
@Composable
fun PtSkeletonBlock(
    modifier: Modifier = Modifier,
    height: Dp = 20.dp,
    shape: Shape = PtTheme.shapes.extraSmall,
    reducedMotionOverride: Boolean? = null,
) {
    val isReducedMotion = rememberReducedMotion(reducedMotionOverride)

    val pulseAlpha = if (isReducedMotion) {
        0.55f
    } else {
        val transition = rememberInfiniteTransition(label = "pt_skeleton_pulse")
        val animatedAlpha by transition.animateFloat(
            initialValue = 0.4f,
            targetValue = 0.8f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = PtMotionTokens.SKELETON_PULSE_MS),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "pt_skeleton_alpha",
        )
        animatedAlpha
    }

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = height)
            .clip(shape)
            .alpha(pulseAlpha)
            .background(PtTheme.colors.surfaceContainerHigh),
    )
}
