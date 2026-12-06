package com.example.camvoid.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object LiquidGlassColors {
    val IosYellow = Color(0xFFFFD60A)
    val IosRed = Color(0xFFFF3B30)
    val IosGreen = Color(0xFF30D158)
    val IosBlue = Color(0xFF0A84FF)

    val GlassBase = Color(0x521C1C1E)
    val GlassBaseElevated = Color(0x732C2C2E)
    val GlassHighlightTop = Color(0x47FFFFFF)
    val GlassHighlightBottom = Color(0x14FFFFFF)
    val GlassRimBright = Color(0x66FFFFFF)
    val GlassRimSubtle = Color(0x1FFFFFFF)
    val GlassActiveYellowFill = Color(0x33FFD60A)
    val GlassActiveYellowRim = Color(0xAAFFD60A)
}

private val CamvoidDarkScheme = darkColorScheme(
    primary = LiquidGlassColors.IosYellow,
    secondary = LiquidGlassColors.IosBlue,
    background = Color.Black,
    surface = Color(0xFF141416),
    onPrimary = Color.Black,
    onBackground = Color.White,
    onSurface = Color.White
)

@Composable
fun CamvoidTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CamvoidDarkScheme,
        content = content
    )
}

/**
 * iOS 26 Liquid Glass surface modifier with translucent dark tint,
 * vertical specular sheen, and crisp diagonal refractive rim highlight.
 */
fun Modifier.liquidGlass(
    shape: Shape = RoundedCornerShape(28.dp),
    elevated: Boolean = false,
    isActive: Boolean = false,
    elevation: Dp = 10.dp
): Modifier {
    val baseColor = when {
        isActive -> LiquidGlassColors.GlassActiveYellowFill
        elevated -> LiquidGlassColors.GlassBaseElevated
        else -> LiquidGlassColors.GlassBase
    }
    val rimBrush = if (isActive) {
        Brush.linearGradient(
            colors = listOf(
                LiquidGlassColors.GlassActiveYellowRim,
                LiquidGlassColors.IosYellow.copy(alpha = 0.25f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                LiquidGlassColors.GlassRimBright,
                LiquidGlassColors.GlassRimSubtle,
                LiquidGlassColors.GlassRimBright.copy(alpha = 0.28f)
            )
        )
    }
    val sheenBrush = Brush.verticalGradient(
        colors = listOf(
            LiquidGlassColors.GlassHighlightTop.copy(alpha = if (elevated) 0.22f else 0.14f),
            baseColor,
            LiquidGlassColors.GlassHighlightBottom.copy(alpha = 0.08f)
        )
    )
    return this
        .shadow(elevation = elevation, shape = shape, clip = false)
        .clip(shape)
        .background(baseColor)
        .background(sheenBrush)
        .border(width = 0.85.dp, brush = rimBrush, shape = shape)
}

@Composable
fun LiquidGlassPill(
    modifier: Modifier = Modifier,
    elevated: Boolean = false,
    isActive: Boolean = false,
    padding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(50)
    val clickModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick
        )
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .liquidGlass(shape = shape, elevated = elevated, isActive = isActive)
            .then(clickModifier)
            .padding(padding),
        contentAlignment = Alignment.Center,
        content = content
    )
}

@Composable
fun LiquidGlassCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    elevated: Boolean = false,
    isActive: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .size(size)
            .liquidGlass(shape = CircleShape, elevated = elevated, isActive = isActive)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center,
        content = content
    )
}
