package com.pixel.player.presentation.components.player.seekbar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixel.player.R

/**
 * Compact metal-style seek bar for the Walkman skin. Interaction, accessibility semantics,
 * keyboard seeking and scrubbing cancellation are shared with the regular seek bars.
 */
@Composable
internal fun WalkmanSeekbar(
    value: () -> Float,
    onValueChange: (Float) -> Unit,
    onValueCommit: (Float) -> Unit,
    onValueCancel: () -> Unit,
    activeTrackColor: Color,
    inactiveTrackColor: Color,
    thumbColor: Color,
    isVisible: Boolean,
    trackEdgePadding: Dp,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val edgePaddingPx = with(density) { trackEdgePadding.coerceAtLeast(0.dp).toPx() }
    val trackThicknessPx = with(density) { 2.5.dp.toPx() }
    val thumbWidthPx = with(density) { 8.dp.toPx() }
    val thumbHeightPx = with(density) { 23.dp.toPx() }
    val thumbRadiusPx = with(density) { 2.dp.toPx() }
    val thumbMetal = Brush.verticalGradient(
        listOf(
            Color(0xFFF7F8F8),
            Color(0xFFB7BDC0),
            Color(0xFF737A7E),
            Color(0xFFE7E9E9)
        )
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(26.dp)
            .seekbarInput(
                value = value,
                enabled = true,
                edgePaddingPx = edgePaddingPx,
                semanticsLabel = stringResource(R.string.cd_playback_position),
                focusColor = activeTrackColor,
                onValueChange = onValueChange,
                onValueCommit = onValueCommit,
                onValueCancel = onValueCancel,
                onInteractionChange = {}
            )
            .drawBehind {
                if (!isVisible) return@drawBehind
                val padding = edgePaddingPx.coerceIn(0f, size.width / 2f)
                val width = (size.width - padding * 2f).coerceAtLeast(0f)
                val centerY = size.height / 2f
                val trackTop = centerY - trackThicknessPx / 2f
                val progress = normalizedSeekValue(value())
                val playedWidth = width * progress

                drawRoundRect(
                    color = inactiveTrackColor,
                    topLeft = Offset(padding, trackTop),
                    size = Size(width, trackThicknessPx),
                    cornerRadius = CornerRadius(trackThicknessPx / 2f)
                )
                if (playedWidth > 0f) {
                    drawRoundRect(
                        color = activeTrackColor,
                        topLeft = Offset(padding, trackTop),
                        size = Size(playedWidth, trackThicknessPx),
                        cornerRadius = CornerRadius(trackThicknessPx / 2f)
                    )
                }

                val thumbCenterX = (padding + playedWidth).coerceIn(padding, padding + width)
                val thumbTop = centerY - thumbHeightPx / 2f
                drawRoundRect(
                    brush = thumbMetal,
                    topLeft = Offset(thumbCenterX - thumbWidthPx / 2f, thumbTop),
                    size = Size(thumbWidthPx, thumbHeightPx),
                    cornerRadius = CornerRadius(thumbRadiusPx)
                )
                drawRoundRect(
                    color = Color(0xFF3C4246),
                    topLeft = Offset(thumbCenterX - thumbWidthPx / 2f, thumbTop),
                    size = Size(thumbWidthPx, thumbHeightPx),
                    cornerRadius = CornerRadius(thumbRadiusPx),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.8.dp.toPx())
                )
                drawLine(
                    color = thumbColor.copy(alpha = 0.55f),
                    start = Offset(thumbCenterX, thumbTop + 3.dp.toPx()),
                    end = Offset(thumbCenterX, thumbTop + thumbHeightPx - 3.dp.toPx()),
                    strokeWidth = 0.7.dp.toPx()
                )
            }
    )
}
