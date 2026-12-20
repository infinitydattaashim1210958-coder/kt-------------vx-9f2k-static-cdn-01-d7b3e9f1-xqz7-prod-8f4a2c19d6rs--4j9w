package com.liquidglass.kit

import androidx.annotation.RawRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Scroll-linked compression controller wired to a scrollable container's `nestedScroll(...)`.
 *  - Scrolling DOWN smoothly shrinks the floating tab bar / search bar into compact icon-only pills.
 *  - Scrolling UP expands them smoothly back to full labeled capsules.
 */
@Stable
class ScrollEdgeCompressionState(private val collapseThresholdPx: Float = 160f) {
    /** 0f = expanded full pill, 1f = compressed compact icon-only pill. */
    var fraction: Float by mutableFloatStateOf(0f)
        private set

    val nestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            val delta = -available.y // positive when scrolling down
            if (delta != 0f) {
                fraction = (fraction + delta / collapseThresholdPx).coerceIn(0f, 1f)
            }
            return Offset.Zero
        }
    }
}

@Composable
fun rememberScrollEdgeCompression(): ScrollEdgeCompressionState =
    remember { ScrollEdgeCompressionState() }

/**
 * Reusable refracting Liquid Glass card with elastic spring press physics and
 * WCAG AA adaptive foreground ink.
 */
@Composable
fun LiquidGlassCard(
    backdrop: LiquidGlassBackdropState,
    @RawRes shaderResId: Int,
    modifier: Modifier = Modifier,
    backdropLuma: Float = 0.92f,
    cornerRadius: Dp = 24.dp,
    elevation: Dp = 10.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val config = LocalLiquidGlassConfig.current
    val palette = AdaptiveLuminance.resolve(backdropLuma, config.glassClarity)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current

    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null) 0.965f else 1f,
        animationSpec = LiquidGlassMotion.elasticTouch(),
        label = "glassCardScale"
    )

    val clickModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null
        ) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .liquidGlass(
                backdrop = backdrop,
                shaderResId = shaderResId,
                cornerRadius = cornerRadius,
                backdropLuma = backdropLuma,
                elevation = elevation
            )
            .then(clickModifier)
            .padding(16.dp)
    ) {
        CompositionLocalProvider(LocalContentColor provides palette.contentColor) {
            Column(content = content)
        }
    }
}

data class LiquidNavItem(
    val id: String,
    val label: String,
    val icon: ImageVector
)

/**
 * Floating pill-shaped Liquid Glass bottom navigation bar hovering above scrollable content.
 * Reacts to [compression] (from [ScrollEdgeCompressionState]) to smoothly shrink into a
 * compact icon-only pill while scrolling down, and expand when scrolling up.
 */
@Composable
fun LiquidFloatingNavBar(
    items: List<LiquidNavItem>,
    selectedId: String,
    onSelect: (String) -> Unit,
    backdrop: LiquidGlassBackdropState,
    @RawRes shaderResId: Int,
    compression: ScrollEdgeCompressionState,
    modifier: Modifier = Modifier,
    backdropLuma: Float = 0.92f,
    accentColor: Color = Color(0xFF0A84FF)
) {
    val config = LocalLiquidGlassConfig.current
    val palette = AdaptiveLuminance.resolve(backdropLuma, config.glassClarity)
    val haptic = LocalHapticFeedback.current

    val animatedCompress by animateFloatAsState(
        targetValue = compression.fraction,
        animationSpec = LiquidGlassMotion.barCompression(),
        label = "navCompress"
    )
    val showLabels = animatedCompress < 0.45f
    val barHeight by animateDpAsState(
        targetValue = if (showLabels) 64.dp else 52.dp,
        animationSpec = LiquidGlassMotion.barCompression(),
        label = "navHeight"
    )
    val horizontalPad by animateDpAsState(
        targetValue = if (showLabels) 16.dp else 10.dp,
        animationSpec = LiquidGlassMotion.barCompression(),
        label = "navPad"
    )

    Row(
        modifier = modifier
            .height(barHeight)
            .liquidGlass(
                backdrop = backdrop,
                shaderResId = shaderResId,
                cornerRadius = 32.dp,
                backdropLuma = backdropLuma,
                elevation = 14.dp
            )
            .padding(horizontal = horizontalPad, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(if (showLabels) 10.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { item ->
            val selected = item.id == selectedId
            val itemScale by animateFloatAsState(
                targetValue = if (selected) 1.04f else 1f,
                animationSpec = LiquidGlassMotion.elasticTouch(),
                label = "navItemScale_${item.id}"
            )

            Row(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = itemScale
                        scaleY = itemScale
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(item.id)
                    }
                    .padding(horizontal = if (showLabels) 12.dp else 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = item.label,
                    tint = if (selected) accentColor else palette.secondaryContentColor,
                    modifier = Modifier.size(21.dp)
                )
                AnimatedVisibility(
                    visible = showLabels,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = item.label,
                            color = if (selected) accentColor else palette.contentColor,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Gel-like fluid morphing pill button: organically stretches & morphs from a compact
 * floating glass trigger into an expanded menu or contextual sheet.
 */
@Composable
fun LiquidMorphButton(
    expanded: Boolean,
    onToggle: (Boolean) -> Unit,
    collapsedLabel: String,
    collapsedIcon: ImageVector,
    backdrop: LiquidGlassBackdropState,
    @RawRes shaderResId: Int,
    modifier: Modifier = Modifier,
    backdropLuma: Float = 0.92f,
    expandedWidth: Dp = 280.dp,
    expandedContent: @Composable ColumnScope.() -> Unit
) {
    val config = LocalLiquidGlassConfig.current
    val palette = AdaptiveLuminance.resolve(backdropLuma, config.glassClarity)
    val haptic = LocalHapticFeedback.current

    val spec = if (expanded) LiquidGlassMotion.morphOpen<Dp>() else LiquidGlassMotion.morphClose<Dp>()
    val width by animateDpAsState(targetValue = if (expanded) expandedWidth else 148.dp, animationSpec = spec, label = "morphW")
    val radius by animateDpAsState(targetValue = if (expanded) 26.dp else 28.dp, animationSpec = spec, label = "morphR")

    val stretchX by animateFloatAsState(
        targetValue = if (expanded) 1f else 0.985f,
        animationSpec = LiquidGlassMotion.elasticTouch(),
        label = "morphStretchX"
    )

    Box(
        modifier = modifier
            .width(width)
            .graphicsLayer { scaleX = stretchX }
            .liquidGlass(
                backdrop = backdrop,
                shaderResId = shaderResId,
                cornerRadius = radius,
                backdropLuma = backdropLuma,
                elevation = if (expanded) 18.dp else 10.dp
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onToggle(!expanded)
            }
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        CompositionLocalProvider(LocalContentColor provides palette.contentColor) {
            if (!expanded) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(collapsedIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(collapsedLabel, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            } else {
                Column(content = expandedContent)
            }
        }
    }
}

/**
 * Bottom-aligned ergonomic Liquid Glass search capsule that compresses with scroll.
 */
@Composable
fun LiquidGlassSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    leadingIcon: ImageVector,
    placeholder: String,
    backdrop: LiquidGlassBackdropState,
    @RawRes shaderResId: Int,
    compression: ScrollEdgeCompressionState,
    modifier: Modifier = Modifier,
    backdropLuma: Float = 0.92f
) {
    val config = LocalLiquidGlassConfig.current
    val palette = AdaptiveLuminance.resolve(backdropLuma, config.glassClarity)
    val collapsed = compression.fraction > 0.65f
    val height by animateDpAsState(
        targetValue = if (collapsed) 44.dp else 52.dp,
        animationSpec = LiquidGlassMotion.barCompression(),
        label = "searchH"
    )

    Row(
        modifier = modifier
            .height(height)
            .liquidGlass(
                backdrop = backdrop,
                shaderResId = shaderResId,
                cornerRadius = 26.dp,
                backdropLuma = backdropLuma,
                elevation = 10.dp
            )
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(leadingIcon, contentDescription = placeholder, tint = palette.secondaryContentColor, modifier = Modifier.size(18.dp))
        if (!collapsed) {
            Spacer(Modifier.width(10.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(placeholder, color = palette.secondaryContentColor, fontSize = 13.sp, maxLines = 1)
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    cursorBrush = SolidColor(palette.contentColor),
                    textStyle = TextStyle(color = palette.contentColor, fontSize = 13.sp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
