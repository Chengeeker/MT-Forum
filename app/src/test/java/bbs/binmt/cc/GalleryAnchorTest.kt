package bbs.binmt.cc

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.*
import org.junit.Test

class GalleryAnchorTest {
    private val source = Rect(10f, -20f, 170f, 140f)
    private val visible = Rect(10f, 0f, 170f, 140f)
    private val bar = Rect(0f, 0f, 400f, 60f)
    private val full = Rect(0f, 0f, 400f, 800f)

    @Test fun schemeOneIgnoresHeaderMaskAndKeepsUnclippedFlight() {
        val anchor = galleryAnchor(source, visible, bar)!!
        assertEquals(source, anchor.bounds)
        assertEquals(0f, anchor.retainedHeight, 0f)
        assertEquals(0f, anchor.obscured, 0f)
        assertEquals(visible, anchor.visible)
        assertEquals(visible, anchor.clipTo(full, 0f))
        assertEquals(Rect(5f, 0f, 285f, 470f), anchor.clipTo(full, .5f))
        assertEquals(full, anchor.clipTo(full, 1f))
    }

    @Test fun chromeAlphaSmoothlyFadesOutBeforeFullScrim() {
        assertEquals(1f, galleryChromeAlpha(0f), 0f)
        val mid = galleryChromeAlpha(0.3f)
        assertTrue(mid in 0.49f..0.51f)
        assertEquals(0f, galleryChromeAlpha(0.6f), 0f)
        assertEquals(0f, galleryChromeAlpha(1f), 0f)
    }

    @Test fun sourceFittingIgnoresTheMaskAndReturnsFromTheZoomedPlane() {
        val image = Size(200f, 100f)
        val anchor = galleryAnchor(source, visible, bar)!!
        assertEquals(Rect(10f, 20f, 170f, 100f), galleryFit(anchor.bounds, image))
        assertEquals(Rect(-160f, 170f, 640f, 570f),
            galleryFit(full, image, ImageTransform(2f, Offset(40f, -30f))))
        assertNull(GalleryOrigin().anchor())
    }

    @Test fun detachedOrEmptyImagesDoNotHaveAFlightTarget() {
        assertNull(galleryAnchor(Rect.Zero, visible, bar))
        assertNull(galleryAnchor(source, Rect.Zero, null))
    }
}
