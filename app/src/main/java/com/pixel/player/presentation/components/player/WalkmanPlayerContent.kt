package com.pixel.player.presentation.components.player

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.pixel.player.presentation.components.LocalMaterialTheme

private const val WALKMAN_COVER_SQUARE_MS = 450

/** Fine horizontal grain catches light like brushed aluminium without becoming a flat gradient. */
private fun DrawScope.drawWalkmanBrushedGrain(alpha: Float = 0.075f) {
    val step = 2.dp.toPx().coerceAtLeast(1f)
    var y = 1.dp.toPx()
    var index = 0
    while (y < size.height - 1.dp.toPx()) {
        drawLine(
            color = if (index % 3 == 0) Color.White.copy(alpha = alpha)
            else Color(0xFF252A2D).copy(alpha = alpha * 0.48f),
            start = Offset(2.dp.toPx(), y),
            end = Offset(size.width - 2.dp.toPx(), y),
            strokeWidth = 0.55.dp.toPx()
        )
        y += step
        index++
    }
}

/**
 * A dedicated layout for the Walkman. It does not borrow Expressive's measurement algorithm:
 * the four original player slots are measured into the fixed physical zones of the reference
 * device. The cover still receives the same animated square-cover state as the existing player.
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
    val squareness = animateFloatAsState(
        targetValue = if (isSquareCover) 1f else 0f,
        animationSpec = tween(WALKMAN_COVER_SQUARE_MS, easing = FastOutSlowInEasing),
        label = "walkmanCoverSquareness"
    )
    val displayBase = if (isOnCoverBackdrop) backgroundColor.copy(alpha = 0.88f) else backgroundColor

    Layout(
        content = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .walkmanArtworkBezel(accent)
                    .padding(7.dp)
                    .clip(RoundedCornerShape(5.dp))
            ) {
                cover(squareness)
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .walkmanDisplayPanel(displayBase, accent)
                    .padding(horizontal = 9.dp, vertical = 3.dp),
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) {
                songMetadata()
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .walkmanProgressPlate()
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) {
                playerProgress()
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .walkmanControlPlate()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) {
                controls()
            }
        },
        modifier = Modifier.fillMaxSize()
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val sideInset = 6.dp.roundToPx()
        val contentWidth = (width - sideInset * 2).coerceAtLeast(0)
        val topBarInset = paddingValues.calculateTopPadding().roundToPx()
        val bottomInset = paddingValues.calculateBottomPadding().roundToPx()
        val topGap = 5.dp.roundToPx()
        val sectionGap = 4.dp.roundToPx()
        val bottomGap = 6.dp.roundToPx()

        // These are the physical panel proportions from the reference, not weights shared
        // with Expressive. The transport zone owns its height so it cannot push the other
        // panels off the screen when its contents animate.
        val metadataHeight = 42.dp.roundToPx()
        // The reference has a slim transport-information strip, not a second large card.
        // Keep enough room for the 40 dp audio-quality touch target and the seek controls.
        val progressHeight = 52.dp.roundToPx()
        val controlsHeight = 193.dp.roundToPx()
        val fixedBelowCover = metadataHeight + progressHeight + controlsHeight +
            sectionGap * 2 + bottomGap
        val coverAvailable = (
            height - topBarInset - topGap - bottomInset - fixedBelowCover
        ).coerceAtLeast(0)

        val wideCoverWidth = contentWidth
        // The non-square option is deliberately a little taller than it is wide, matching
        // the recessed portrait window in the physical Walkman reference.
        val wideCoverHeight = minOf(
            (wideCoverWidth * 1.08f).toInt(),
            coverAvailable
        )
        val squareSide = minOf(
            (contentWidth - 24.dp.roundToPx()).coerceAtLeast(0),
            coverAvailable
        )
        val amount = squareness.value.coerceIn(0f, 1f)
        val coverWidth = lerp(wideCoverWidth, squareSide, amount).toInt().coerceAtLeast(0)
        val coverHeight = lerp(wideCoverHeight, squareSide, amount).toInt().coerceAtLeast(0)

        val coverPlaceable = measurables[0].measure(Constraints.fixed(coverWidth, coverHeight))
        val metadataPlaceable = measurables[1].measure(
            Constraints.fixed(contentWidth, metadataHeight)
        )
        val progressPlaceable = measurables[2].measure(
            Constraints.fixed(contentWidth, progressHeight)
        )
        val controlsPlaceable = measurables[3].measure(
            Constraints.fixed(contentWidth, controlsHeight)
        )

        val coverTop = topBarInset + topGap
        val metadataTop = coverTop + coverHeight + sectionGap
        val progressTop = metadataTop + metadataHeight + sectionGap
        val controlsTop = progressTop + progressHeight + sectionGap

        layout(width, height) {
            coverPlaceable.placeRelative((width - coverWidth) / 2, coverTop)
            metadataPlaceable.placeRelative(sideInset, metadataTop)
            progressPlaceable.placeRelative(sideInset, progressTop)
            controlsPlaceable.placeRelative(sideInset, controlsTop)
        }
    }
}

/**
 * Draws the single outer case and the recessed status-window. The shell follows the active
 * player palette, so album-art colour adaptation remains owned by the app's existing theme.
 */
internal fun Modifier.walkmanDeviceBackdrop(
    shell: Color,
    accent: Color,
    statusBarHeightPx: Float
): Modifier = drawWithCache {
    val body = Brush.verticalGradient(
        listOf(
            accent.copy(alpha = 0.90f),
            shell,
            accent.copy(alpha = 0.55f),
            shell.copy(alpha = 0.98f)
        )
    )
    val edgeMetal = Brush.horizontalGradient(
        listOf(
            Color(0xFF25292C),
            Color(0xFFB7BCBF),
            Color(0xFF5C6266),
            Color(0xFFE0E2E3),
            Color(0xFF34393C)
        )
    )
    val statusMetal = Brush.verticalGradient(
        listOf(
            Color(0xFFF0F1F1),
            Color(0xFF8A9094),
            Color(0xFFD8DADB),
            Color(0xFF747A7E)
        )
    )
    onDrawBehind {
        drawRect(body)
        drawRoundRect(
            brush = edgeMetal,
            topLeft = Offset(2.dp.toPx(), 2.dp.toPx()),
            size = Size(size.width - 4.dp.toPx(), size.height - 4.dp.toPx()),
            cornerRadius = CornerRadius(17.dp.toPx()),
            style = Stroke(width = 2.dp.toPx())
        )
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.38f),
            topLeft = Offset(7.dp.toPx(), 7.dp.toPx()),
            size = Size(size.width - 14.dp.toPx(), size.height - 14.dp.toPx()),
            cornerRadius = CornerRadius(13.dp.toPx()),
            style = Stroke(width = 1.dp.toPx())
        )

        if (statusBarHeightPx > 10.dp.toPx()) {
            val left = 9.dp.toPx()
            val top = 3.dp.toPx()
            val panelWidth = (size.width - left * 2).coerceAtLeast(0f)
            val panelHeight = statusBarHeightPx - 5.dp.toPx()
            drawRoundRect(
                brush = statusMetal,
                topLeft = Offset(left, top),
                size = Size(panelWidth, panelHeight),
                cornerRadius = CornerRadius(9.dp.toPx())
            )
            drawRoundRect(
                color = Color(0xFF303538),
                topLeft = Offset(left + 7.dp.toPx(), top + 5.dp.toPx()),
                size = Size(
                    (panelWidth - 14.dp.toPx()).coerceAtLeast(0f),
                    (panelHeight - 10.dp.toPx()).coerceAtLeast(0f)
                ),
                cornerRadius = CornerRadius(5.dp.toPx())
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.32f),
                topLeft = Offset(left + 9.dp.toPx(), top + 7.dp.toPx()),
                size = Size(
                    (panelWidth - 18.dp.toPx()).coerceAtLeast(0f),
                    (panelHeight - 14.dp.toPx()).coerceAtLeast(0f)
                ),
                cornerRadius = CornerRadius(3.dp.toPx()),
                style = Stroke(width = 0.8.dp.toPx())
            )
        }

        // Continuous side rails: the screen reads as one device, not four cards stacked up.
        drawLine(
            brush = edgeMetal,
            start = Offset(4.dp.toPx(), statusBarHeightPx + 4.dp.toPx()),
            end = Offset(4.dp.toPx(), size.height - 9.dp.toPx()),
            strokeWidth = 3.dp.toPx()
        )
        drawLine(
            brush = edgeMetal,
            start = Offset(size.width - 4.dp.toPx(), statusBarHeightPx + 4.dp.toPx()),
            end = Offset(size.width - 4.dp.toPx(), size.height - 9.dp.toPx()),
            strokeWidth = 3.dp.toPx()
        )
        drawWalkmanScrew(Offset(10.dp.toPx(), size.height - 11.dp.toPx()), 3.dp.toPx())
        drawWalkmanScrew(Offset(size.width - 10.dp.toPx(), size.height - 11.dp.toPx()), 3.dp.toPx())
    }
}

/** Narrow brushed trim along the source/output header, leaving its text and taps native. */
internal fun Modifier.walkmanTopBarFrame(
    accent: Color,
    statusBarHeightPx: Float
): Modifier = drawWithCache {
    val lowerLip = Brush.verticalGradient(
        listOf(Color.Transparent, Color(0xFF303437).copy(alpha = 0.60f), Color(0xFFE0E2E3).copy(alpha = 0.72f))
    )
    val statusSteel = Brush.verticalGradient(
        listOf(Color(0xFFF0F1F1), Color(0xFF9BA1A4), Color(0xFFDDE0E1), Color(0xFF777E82))
    )
    onDrawBehind {
        drawRect(accent.copy(alpha = 0.96f))
        // The system status indicators sit over a real recessed glass window, as in the
        // reference hardware. Keep this plate inside the top app bar's inset area.
        val statusHeight = (if (statusBarHeightPx > 0f) statusBarHeightPx else 24.dp.toPx()) + 7.dp.toPx()
        val side = 12.dp.toPx()
        drawRoundRect(
            color = Color(0xFF202427),
            topLeft = Offset(side - 2.dp.toPx(), 1.dp.toPx()),
            size = Size((size.width - side * 2 + 4.dp.toPx()).coerceAtLeast(0f), statusHeight),
            cornerRadius = CornerRadius(10.dp.toPx())
        )
        drawRoundRect(
            brush = statusSteel,
            topLeft = Offset(side, 2.dp.toPx()),
            size = Size((size.width - side * 2).coerceAtLeast(0f), (statusHeight - 2.dp.toPx()).coerceAtLeast(0f)),
            cornerRadius = CornerRadius(8.dp.toPx())
        )
        drawRoundRect(
            color = Color(0xFF24292C),
            topLeft = Offset(side + 5.dp.toPx(), 6.dp.toPx()),
            size = Size(
                (size.width - side * 2 - 10.dp.toPx()).coerceAtLeast(0f),
                (statusHeight - 10.dp.toPx()).coerceAtLeast(0f)
            ),
            cornerRadius = CornerRadius(5.dp.toPx())
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.34f),
            topLeft = Offset(side + 7.dp.toPx(), 8.dp.toPx()),
            size = Size(
                (size.width - side * 2 - 14.dp.toPx()).coerceAtLeast(0f),
                (statusHeight - 14.dp.toPx()).coerceAtLeast(0f)
            ),
            cornerRadius = CornerRadius(3.dp.toPx()),
            style = Stroke(width = 0.7.dp.toPx())
        )
        drawRect(
            brush = lowerLip,
            topLeft = Offset(0f, size.height - 2.dp.toPx()),
            size = Size(size.width, 2.dp.toPx())
        )
    }
}

/** Metallic circular/squared hardware for the top bar and the favorite key. */
internal fun Modifier.walkmanMetalButton(
    shape: Shape = RoundedCornerShape(10.dp),
    cornerRadius: Dp = 10.dp,
    accent: Color = Color(0xFF7D2832),
    active: Boolean = false
): Modifier = this
    .clip(shape)
    .drawWithCache {
        val radius = cornerRadius.toPx()
        val steel = Brush.verticalGradient(
            listOf(
                Color(0xFFF0F1F1),
                Color(0xFFADB2B5),
                Color(0xFF6D7478),
                Color(0xFFE0E2E3)
            )
        )
        onDrawBehind {
            drawRoundRect(
                color = Color(0xFF171B1D).copy(alpha = 0.9f),
                cornerRadius = CornerRadius(radius)
            )
            drawRoundRect(
                brush = steel,
                topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
                size = Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()),
                cornerRadius = CornerRadius((radius - 1.dp.toPx()).coerceAtLeast(1f))
            )
            drawRoundRect(
                color = Color(0xFF33393D),
                topLeft = Offset(3.dp.toPx(), 3.dp.toPx()),
                size = Size(size.width - 6.dp.toPx(), size.height - 6.dp.toPx()),
                cornerRadius = CornerRadius((radius - 3.dp.toPx()).coerceAtLeast(1f)),
                style = Stroke(width = 1.dp.toPx())
            )
            drawRoundRect(
                color = if (active) accent else Color.White.copy(alpha = 0.68f),
                topLeft = Offset(4.dp.toPx(), 4.dp.toPx()),
                size = Size(size.width - 8.dp.toPx(), size.height - 8.dp.toPx()),
                cornerRadius = CornerRadius((radius - 4.dp.toPx()).coerceAtLeast(1f)),
                style = Stroke(width = if (active) 2.dp.toPx() else 0.7.dp.toPx())
            )
        }
    }

/** Brushed steel lip and dark well around the moving artwork carousel. */
private fun Modifier.walkmanArtworkBezel(accent: Color): Modifier = drawWithCache {
    val steel = Brush.verticalGradient(
        listOf(
            Color(0xFFE7E8E8),
            Color(0xFF8A9093),
            Color(0xFFD2D5D6),
            Color(0xFF4F5559),
            Color(0xFFDDE0E1)
        )
    )
    onDrawBehind {
        drawRoundRect(
            color = Color(0xFF25292C),
            cornerRadius = CornerRadius(12.dp.toPx())
        )
        drawRoundRect(
            brush = steel,
            topLeft = Offset(2.dp.toPx(), 2.dp.toPx()),
            size = Size(size.width - 4.dp.toPx(), size.height - 4.dp.toPx()),
            cornerRadius = CornerRadius(10.dp.toPx())
        )
        drawRoundRect(
            color = accent.copy(alpha = 0.28f),
            topLeft = Offset(5.dp.toPx(), 5.dp.toPx()),
            size = Size(size.width - 10.dp.toPx(), size.height - 10.dp.toPx()),
            cornerRadius = CornerRadius(7.dp.toPx())
        )
        drawWalkmanScrew(Offset(9.dp.toPx(), 9.dp.toPx()), 3.dp.toPx())
        drawWalkmanScrew(Offset(size.width - 9.dp.toPx(), 9.dp.toPx()), 3.dp.toPx())
        drawWalkmanScrew(Offset(9.dp.toPx(), size.height - 9.dp.toPx()), 3.dp.toPx())
        drawWalkmanScrew(Offset(size.width - 9.dp.toPx(), size.height - 9.dp.toPx()), 3.dp.toPx())
    }
}

/** A lacquered song-name window and metallic face; all inks follow the current album palette. */
private fun Modifier.walkmanDisplayPanel(background: Color, accent: Color): Modifier = drawWithCache {
    val display = Brush.verticalGradient(
        listOf(
            accent.copy(alpha = 0.76f),
            background,
            accent.copy(alpha = 0.55f)
        )
    )
    onDrawBehind {
        drawRoundRect(
            brush = display,
            cornerRadius = CornerRadius(8.dp.toPx())
        )
        drawRoundRect(
            color = Color(0xFF272326),
            topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
            size = Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()),
            cornerRadius = CornerRadius(8.dp.toPx()),
            style = Stroke(width = 1.4.dp.toPx())
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.62f),
            topLeft = Offset(3.dp.toPx(), 3.dp.toPx()),
            size = Size(size.width - 6.dp.toPx(), size.height - 6.dp.toPx()),
            cornerRadius = CornerRadius(6.dp.toPx()),
            style = Stroke(width = 0.7.dp.toPx())
        )
    }
}

/** Silver progress plate, with one continuous bevel rather than an oversized separate card. */
private fun Modifier.walkmanProgressPlate(): Modifier = drawWithCache {
    val steel = Brush.verticalGradient(
        listOf(
            Color(0xFFE6E8E9),
            Color(0xFF989EA2),
            Color(0xFFD9DCDE),
            Color(0xFF777D81)
        )
    )
    onDrawBehind {
        drawRoundRect(brush = steel, cornerRadius = CornerRadius(10.dp.toPx()))
        drawWalkmanBrushedGrain(0.055f)
        drawRoundRect(
            color = Color(0xFF24292C),
            topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
            size = Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()),
            cornerRadius = CornerRadius(9.dp.toPx()),
            style = Stroke(width = 1.5.dp.toPx())
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.72f),
            topLeft = Offset(3.dp.toPx(), 3.dp.toPx()),
            size = Size(size.width - 6.dp.toPx(), size.height - 6.dp.toPx()),
            cornerRadius = CornerRadius(7.dp.toPx()),
            style = Stroke(width = 0.7.dp.toPx())
        )
    }
}

/** Deep control bay with a dark inner cavity; the physical keys draw over this faceplate. */
private fun Modifier.walkmanControlPlate(): Modifier = drawWithCache {
    val steel = Brush.verticalGradient(
        listOf(
            Color(0xFFE7E9EA),
            Color(0xFF8C9296),
            Color(0xFFD4D7D9),
            Color(0xFF62696D),
            Color(0xFFDDE0E1)
        )
    )
    onDrawBehind {
        drawRoundRect(brush = steel, cornerRadius = CornerRadius(15.dp.toPx()))
        drawWalkmanBrushedGrain(0.065f)
        drawRoundRect(
            color = Color(0xFF202427),
            topLeft = Offset(2.dp.toPx(), 2.dp.toPx()),
            size = Size(size.width - 4.dp.toPx(), size.height - 4.dp.toPx()),
            cornerRadius = CornerRadius(13.dp.toPx()),
            style = Stroke(width = 1.6.dp.toPx())
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.66f),
            topLeft = Offset(4.dp.toPx(), 4.dp.toPx()),
            size = Size(size.width - 8.dp.toPx(), size.height - 8.dp.toPx()),
            cornerRadius = CornerRadius(11.dp.toPx()),
            style = Stroke(width = 0.7.dp.toPx())
        )
        drawWalkmanScrew(Offset(10.dp.toPx(), 10.dp.toPx()), 3.dp.toPx())
        drawWalkmanScrew(Offset(size.width - 10.dp.toPx(), 10.dp.toPx()), 3.dp.toPx())
        drawWalkmanScrew(Offset(10.dp.toPx(), size.height - 10.dp.toPx()), 3.dp.toPx())
        drawWalkmanScrew(Offset(size.width - 10.dp.toPx(), size.height - 10.dp.toPx()), 3.dp.toPx())
    }
}

/** The upper roller and lower silver key face from the reference transport deck. */
internal fun DrawScope.drawWalkmanTransportKey() {
    val wide = size.width >= size.height * 1.35f
    val rollerHeight = size.height * if (wide) 0.28f else 0.42f
    val roller = Brush.verticalGradient(
        listOf(Color(0xFF080A0B), Color(0xFF53595D), Color(0xFF15191C), Color(0xFF050607))
    )
    val key = Brush.verticalGradient(
        listOf(Color(0xFFF4F5F5), Color(0xFFBFC4C6), Color(0xFF7F868A), Color(0xFFE0E2E3))
    )
    val corner = if (wide) 11.dp.toPx() else 9.dp.toPx()
    drawRoundRect(
        color = Color(0xFF171B1E),
        cornerRadius = CornerRadius(corner)
    )
    drawRoundRect(
        brush = roller,
        topLeft = Offset(3.dp.toPx(), 3.dp.toPx()),
        size = Size(size.width - 6.dp.toPx(), (rollerHeight - 2.dp.toPx()).coerceAtLeast(0f)),
        cornerRadius = CornerRadius(corner - 2.dp.toPx())
    )
    drawLine(
        color = Color.White.copy(alpha = 0.64f),
        start = Offset(5.dp.toPx(), rollerHeight * 0.48f),
        end = Offset(size.width - 5.dp.toPx(), rollerHeight * 0.48f),
        strokeWidth = 0.9.dp.toPx()
    )
    drawRoundRect(
        brush = key,
        topLeft = Offset(4.dp.toPx(), rollerHeight),
        size = Size(size.width - 8.dp.toPx(), (size.height - rollerHeight - 4.dp.toPx()).coerceAtLeast(0f)),
        cornerRadius = CornerRadius(if (wide) 8.dp.toPx() else 7.dp.toPx())
    )
    val faceTop = rollerHeight + (size.height - rollerHeight) * 0.70f
    repeat(3) { index ->
        val y = faceTop + index * 3.dp.toPx()
        if (y < size.height - 4.dp.toPx()) {
            drawLine(
                color = Color(0xFF555C60).copy(alpha = 0.88f),
                start = Offset(7.dp.toPx(), y),
                end = Offset(size.width - 7.dp.toPx(), y),
                strokeWidth = 0.8.dp.toPx()
            )
            drawLine(
                color = Color.White.copy(alpha = 0.52f),
                start = Offset(7.dp.toPx(), y + 1.dp.toPx()),
                end = Offset(size.width - 7.dp.toPx(), y + 1.dp.toPx()),
                strokeWidth = 0.6.dp.toPx()
            )
        }
    }
    drawRoundRect(
        color = Color(0xFF22272A),
        topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
        size = Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()),
        cornerRadius = CornerRadius(corner),
        style = Stroke(width = 1.2.dp.toPx())
    )
    drawRoundRect(
        color = Color.White.copy(alpha = 0.65f),
        topLeft = Offset(2.dp.toPx(), 2.dp.toPx()),
        size = Size(size.width - 4.dp.toPx(), size.height - 4.dp.toPx()),
        cornerRadius = CornerRadius(corner - 1.dp.toPx()),
        style = Stroke(width = 0.7.dp.toPx())
    )
}

private fun DrawScope.drawWalkmanScrew(center: Offset, radius: Float) {
    drawCircle(color = Color(0xFF34393D), radius = radius * 1.35f, center = center)
    drawCircle(
        brush = Brush.linearGradient(
            listOf(Color(0xFFF8F9F9), Color(0xFF7D8488), Color(0xFFE0E2E3)),
            start = center - Offset(radius, radius),
            end = center + Offset(radius, radius)
        ),
        radius = radius,
        center = center
    )
    drawLine(
        color = Color(0xFF353B3F),
        start = center - Offset(radius * 0.44f, radius * 0.11f),
        end = center + Offset(radius * 0.44f, radius * 0.11f),
        strokeWidth = (radius * 0.18f).coerceAtLeast(1f)
    )
}
