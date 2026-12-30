package com.pixel.player.presentation.components.player

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class WalkmanPlayerContentTest {

    @Test
    fun `reference sized window uses its original pixel geometry`() {
        val viewport = calculateWalkmanViewport(709, 1536)

        assertThat(viewport.scale).isEqualTo(1f)
        assertThat(viewport.origin).isEqualTo(IntOffset.Zero)
        assertThat(viewport.size).isEqualTo(IntSize(709, 1536))
        assertThat(viewport.map(WalkmanReferenceRect(47, 222, 615, 674)))
            .isEqualTo(WalkmanReferenceRect(47, 222, 615, 674))
    }

    @Test
    fun `matching phone aspect ratio fills the window without distortion`() {
        val viewport = calculateWalkmanViewport(384, 832)

        assertThat(viewport.size).isEqualTo(IntSize(384, 832))
        assertThat(viewport.origin).isEqualTo(IntOffset.Zero)
        assertThat(viewport.scale).isWithin(0.0001f).of(384f / 709f)
    }

    @Test
    fun `shorter window letterboxes instead of stretching the device`() {
        val viewport = calculateWalkmanViewport(384, 760)

        assertThat(viewport.size.width).isLessThan(384)
        assertThat(viewport.size.height).isEqualTo(760)
        assertThat(viewport.origin.x).isGreaterThan(0)
        assertThat(viewport.origin.y).isEqualTo(0)
    }

    @Test
    fun `zero sized constraints produce a safe empty viewport`() {
        val viewport = calculateWalkmanViewport(0, 0)

        assertThat(viewport.scale).isEqualTo(0f)
        assertThat(viewport.size).isEqualTo(IntSize.Zero)
        assertThat(viewport.origin).isEqualTo(IntOffset.Zero)
    }
}
