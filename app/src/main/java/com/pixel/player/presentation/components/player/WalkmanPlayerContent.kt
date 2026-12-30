package com.pixel.player.presentation.components.player

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.weight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.pixel.player.R
import kotlin.math.min
import kotlin.math.roundToInt

internal val WalkmanInk = androidx.compose.ui.graphics.Color(0xFF2D1D20)
internal val WalkmanBurgundy = androidx.compose.ui.graphics.Color(0xFF742C35)

internal const val WALKMAN_REFERENCE_WIDTH = 709
internal const val WALKMAN_REFERENCE_HEIGHT = 1536

/** A rectangle measured in the reference image's pixel coordinates. */
internal data class WalkmanReferenceRect(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int
)

/** Uniformly fits the reference device inside the available window, without stretching it. */
internal data class WalkmanViewport(
    val scale: Float,
    val origin: IntOffset,
    val size: IntSize
) {
    fun map(rect: WalkmanReferenceRect): WalkmanReferenceRect = WalkmanReferenceRect(
        left = origin.x + (rect.left * scale).roundToInt(),
        top = origin.y + (rect.top * scale).roundToInt(),
        width = (rect.width * scale).roundToInt().coerceAtLeast(0),
        height = (rect.height * scale).roundToInt().coerceAtLeast(0)
    )
}

internal fun calculateWalkmanViewport(widthPx: Int, heightPx: Int): WalkmanViewport {
    if (widthPx <= 0 || heightPx <= 0) {
        return WalkmanViewport(0f, IntOffset.Zero, IntSize.Zero)
    }
    val scale = min(
        widthPx.toFloat() / WALKMAN_REFERENCE_WIDTH,
        heightPx.toFloat() / WALKMAN_REFERENCE_HEIGHT
    )
    val fittedWidth = (WALKMAN_REFERENCE_WIDTH * scale).roundToInt().coerceAtLeast(1)
    val fittedHeight = (WALKMAN_REFERENCE_HEIGHT * scale).roundToInt().coerceAtLeast(1)
    return WalkmanViewport(
        scale = scale,
        origin = IntOffset((widthPx - fittedWidth) / 2, (heightPx - fittedHeight) / 2),
        size = IntSize(fittedWidth, fittedHeight)
    )
}

private val WalkmanCoverRect = WalkmanReferenceRect(47, 222, 615, 674)
private val WalkmanMetadataRect = WalkmanReferenceRect(39, 944, 632, 66)
private val WalkmanProgressRect = WalkmanReferenceRect(38, 1017, 636, 89)
private val WalkmanControlsRect = WalkmanReferenceRect(21, 1126, 667, 390)

/**
 * The Walkman is a fixed-proportion physical faceplate with live player content placed over it.
 * Only the decorative device is raster artwork; artwork, metadata, progress and controls remain
 * the existing Compose content supplied by the player.
 */
@Composable
internal fun WalkmanPlayerContent(
    cover: @Composable (Modifier) -> Unit,
    songMetadata: @Composable () -> Unit,
    playerProgress: @Composable () -> Unit,
    controls: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    Layout(
        content = {
            WalkmanSkinArtwork()
            Box(Modifier.fillMaxSize()) { cover(Modifier.fillMaxSize()) }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { songMetadata() }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { playerProgress() }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { controls() }
        },
        modifier = modifier.fillMaxSize()
    ) { measurables, constraints ->
        val viewport = calculateWalkmanViewport(
            widthPx = constraints.maxWidth,
            heightPx = constraints.maxHeight
        )
        val rects = listOf(
            WalkmanReferenceRect(0, 0, WALKMAN_REFERENCE_WIDTH, WALKMAN_REFERENCE_HEIGHT),
            WalkmanCoverRect,
            WalkmanMetadataRect,
            WalkmanProgressRect,
            WalkmanControlsRect
        ).map(viewport::map)

        val placeables = measurables.mapIndexed { index, measurable ->
            val rect = rects[index]
            measurable.measure(
                Constraints.fixed(
                    width = rect.width.coerceAtLeast(0),
                    height = rect.height.coerceAtLeast(0)
                )
            )
        }

        layout(constraints.maxWidth, constraints.maxHeight) {
            placeables.forEachIndexed { index, placeable ->
                val rect = rects[index]
                placeable.placeRelative(rect.left, rect.top)
            }
        }
    }
}

@Composable
private fun WalkmanSkinArtwork() {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Top
    ) {
        listOf(
            R.drawable.voxo_walkman_skin_slice_1,
            R.drawable.voxo_walkman_skin_slice_2,
            R.drawable.voxo_walkman_skin_slice_3,
            R.drawable.voxo_walkman_skin_slice_4,
            R.drawable.voxo_walkman_skin_slice_5,
            R.drawable.voxo_walkman_skin_slice_6
        ).forEach { drawable ->
            Image(
                painter = painterResource(drawable),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        }
    }
}
