package com.pixel.player.presentation.components.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixel.player.presentation.components.LocalMaterialTheme

/**
 * Walkman is a visual shell around the player's existing content slots. Playback, seeking,
 * carousel gestures, metadata, progress and toolbar actions remain owned by their current
 * components; this function only frames and surfaces them.
 */
@Composable
internal fun WalkmanPlayerContent(
    isSquareCover: Boolean,
    paddingValues: PaddingValues,
    backgroundColor: Color,
    isOnCoverBackdrop: Boolean,
    cover: @Composable (squareness: State<Float>) -> Unit,
    songMetadata: @Composable () -> Unit,
    playerProgress: @Composable () -> Unit,
    controls: @Composable () -> Unit
) {
    val palette = LocalMaterialTheme.current
    val accent = palette.primary
    val shell = palette.primaryContainer

    Box(
        modifier = Modifier
            .fillMaxSize()
            .walkmanChassis(shell, accent)
    ) {
        // Keep the side rails visible around the inset body, like the metal side walls
        // of a portable cassette player.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp)
        ) {
            ExpressivePlayerContent(
                isSquareCover = isSquareCover,
                paddingValues = paddingValues,
                backgroundColor = backgroundColor,
                isOnCoverBackdrop = isOnCoverBackdrop,
                cover = { squareness ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .walkmanArtworkBezel(accent)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(8.dp)
                                .clip(RoundedCornerShape(8.dp))
                        ) {
                            cover(squareness)
                        }
                    }
                },
                songMetadata = {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 7.dp)
                            .walkmanDisplayPanel(backgroundColor, accent)
                            .padding(horizontal = 11.dp, vertical = 4.dp)
                    ) {
                        songMetadata()
                    }
                },
                playerProgress = {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 7.dp)
                            .walkmanMetalPanel(12.dp)
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        playerProgress()
                    }
                },
                controls = {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp)
                            .walkmanMetalPanel(18.dp)
                            .padding(horizontal = 5.dp, vertical = 8.dp)
                    ) {
                        controls()
                    }
                }
            )
        }
    }
}

/** A palette-tinted case with brushed-metal rails, inset seams and small corner fasteners. */
private fun Modifier.walkmanChassis(shell: Color, accent: Color): Modifier = drawWithCache {
    val body = Brush.verticalGradient(
        listOf(
            accent.copy(alpha = 0.78f),
            shell,
            accent.copy(alpha = 0.52f),
            shell.copy(alpha = 0.96f)
        )
    )
    val rail = Brush.horizontalGradient(
        listOf(
            Color(0xFF25282B),
            Color(0xFFB9BEC1),
            Color(0xFF555A5E),
            Color(0xFFE0E2E3),
            Color(0xFF34383B)
        )
    )
    val screwRadius = 3.2.dp.toPx()
    val inset = 3.dp.toPx()
    onDrawBehind {
        drawRect(body)
        drawRoundRect(
            brush = rail,
            topLeft = Offset(inset, inset),
            size = Size(size.width - inset * 2, size.height - inset * 2),
            cornerRadius = CornerRadius(17.dp.toPx()),
            style = Stroke(width = 2.dp.toPx())
        )
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.42f),
            topLeft = Offset(7.dp.toPx(), 7.dp.toPx()),
            size = Size(size.width - 14.dp.toPx(), size.height - 14.dp.toPx()),
            cornerRadius = CornerRadius(14.dp.toPx()),
            style = Stroke(width = 1.dp.toPx())
        )
        drawWalkmanScrew(Offset(12.dp.toPx(), 12.dp.toPx()), screwRadius)
        drawWalkmanScrew(Offset(size.width - 12.dp.toPx(), 12.dp.toPx()), screwRadius)
        drawWalkmanScrew(Offset(12.dp.toPx(), size.height - 12.dp.toPx()), screwRadius)
        drawWalkmanScrew(Offset(size.width - 12.dp.toPx(), size.height - 12.dp.toPx()), screwRadius)
    }
}

/** Thick recessed metal frame around the live album carousel. */
private fun Modifier.walkmanArtworkBezel(accent: Color): Modifier = drawWithCache {
    val steel = Brush.verticalGradient(
        listOf(
            Color(0xFFE5E7E8),
            Color(0xFF777D81),
            Color(0xFFC9CCCE),
            Color(0xFF565C60),
            Color(0xFFD9DCDE)
        )
    )
    val darkInset = accent.copy(alpha = 0.28f)
    val screwRadius = 3.dp.toPx()
    onDrawBehind {
        drawRoundRect(
            color = darkInset,
            cornerRadius = CornerRadius(14.dp.toPx())
        )
        drawRoundRect(
            brush = steel,
            topLeft = Offset(3.dp.toPx(), 3.dp.toPx()),
            size = Size(size.width - 6.dp.toPx(), size.height - 6.dp.toPx()),
            cornerRadius = CornerRadius(12.dp.toPx())
        )
        drawRoundRect(
            color = Color(0xFF24282B),
            topLeft = Offset(7.dp.toPx(), 7.dp.toPx()),
            size = Size(size.width - 14.dp.toPx(), size.height - 14.dp.toPx()),
            cornerRadius = CornerRadius(9.dp.toPx()),
            style = Stroke(width = 2.dp.toPx())
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.76f),
            topLeft = Offset(4.dp.toPx(), 4.dp.toPx()),
            size = Size(size.width - 8.dp.toPx(), size.height - 8.dp.toPx()),
            cornerRadius = CornerRadius(11.dp.toPx()),
            style = Stroke(width = 1.dp.toPx())
        )
        drawWalkmanScrew(Offset(9.dp.toPx(), 9.dp.toPx()), screwRadius)
        drawWalkmanScrew(Offset(size.width - 9.dp.toPx(), 9.dp.toPx()), screwRadius)
        drawWalkmanScrew(Offset(9.dp.toPx(), size.height - 9.dp.toPx()), screwRadius)
        drawWalkmanScrew(Offset(size.width - 9.dp.toPx(), size.height - 9.dp.toPx()), screwRadius)
    }
}

/** Dark display window tinted by the active album palette, with a bright metal lip. */
private fun Modifier.walkmanDisplayPanel(background: Color, accent: Color): Modifier = drawWithCache {
    val screen = Brush.verticalGradient(
        listOf(
            accent.copy(alpha = 0.30f),
            background,
            background.copy(alpha = 0.92f)
        )
    )
    onDrawBehind {
        drawRoundRect(screen, cornerRadius = CornerRadius(8.dp.toPx()))
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.72f),
            topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
            size = Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()),
            cornerRadius = CornerRadius(8.dp.toPx()),
            style = Stroke(width = 1.5.dp.toPx())
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.48f),
            topLeft = Offset(3.dp.toPx(), 3.dp.toPx()),
            size = Size(size.width - 6.dp.toPx(), size.height - 6.dp.toPx()),
            cornerRadius = CornerRadius(6.dp.toPx()),
            style = Stroke(width = 0.8.dp.toPx())
        )
    }
}

/** Brushed silver faceplate used behind the time readout and mechanical control bay. */
private fun Modifier.walkmanMetalPanel(corner: Dp): Modifier = drawWithCache {
    val metal = Brush.verticalGradient(
        listOf(
            Color(0xFFE4E6E7),
            Color(0xFF8F9599),
            Color(0xFFD7DADC),
            Color(0xFF70767A),
            Color(0xFFE1E3E4)
        )
    )
    onDrawBehind {
        drawRoundRect(metal, cornerRadius = CornerRadius(corner.toPx()))
        drawRoundRect(
            color = Color(0xFF25292C),
            topLeft = Offset(2.dp.toPx(), 2.dp.toPx()),
            size = Size(size.width - 4.dp.toPx(), size.height - 4.dp.toPx()),
            cornerRadius = CornerRadius((corner - 2.dp).coerceAtLeast(2.dp).toPx()),
            style = Stroke(width = 1.5.dp.toPx())
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.78f),
            topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
            size = Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()),
            cornerRadius = CornerRadius(corner.toPx()),
            style = Stroke(width = 0.9.dp.toPx())
        )
    }
}

private fun DrawScope.drawWalkmanScrew(center: Offset, radius: Float) {
    drawCircle(color = Color(0xFF34393D), radius = radius * 1.28f, center = center)
    drawCircle(
        brush = Brush.linearGradient(
            listOf(Color(0xFFF5F6F6), Color(0xFF7C8387), Color(0xFFD6D9DA)),
            start = center - Offset(radius, radius),
            end = center + Offset(radius, radius)
        ),
        radius = radius,
        center = center
    )
    drawLine(
        color = Color(0xFF41474B),
        start = center - Offset(radius * 0.42f, radius * 0.12f),
        end = center + Offset(radius * 0.42f, radius * 0.12f),
        strokeWidth = (radius * 0.18f).coerceAtLeast(1f)
    )
}
