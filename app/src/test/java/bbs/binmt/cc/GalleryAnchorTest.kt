package bbs.binmt.cc

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import org.junit.Assert.*
import org.junit.Test

class GalleryAnchorTest {
    private val source = Rect(10f, -20f, 170f, 140f)
    private val visible = Rect(10f, 0f, 170f, 140f)
    private val bar = Rect(0f, 0f, 400f, 60f)
    private val full = Rect(0f, 0f, 400f, 800f)

    @Test fun partialHeaderKeepsImagePlaneAndTheGlassStrip() {
        val anchor = galleryAnchor(source, visible, bar)!!
        assertEquals(source, anchor.bounds)
        assertEquals(80f, anchor.retainedHeight, 0f)
        assertEquals(Rect(10f, 60f, 170f, 140f), anchor.clipTo(full, 0f))
        assertEquals(60f, anchor.clipTo(full, .5f).top, .001f)
        assertEquals(full, anchor.clipTo(full, 1f))
        assertEquals(30f, anchor.clipTo(full, .75f).top, .001f)
    }

    @Test fun immersiveHeaderUsesItsActualPositionAndAncestorClipping() {
        val moving = galleryAnchor(source, visible, Rect(0f, -40f, 400f, 20f))!!
        assertEquals(20f, moving.visible.top, 0f)
        val hidden = galleryAnchor(source, visible, Rect(0f, -60f, 400f, 0f))!!
        assertEquals(visible, hidden.visible)
        assertEquals(0f, hidden.retainedHeight, 0f)
        assertEquals(hidden, galleryAnchor(source, visible, null))
        assertEquals(hidden, galleryAnchor(source, visible, Rect(200f, 0f, 400f, 60f)))
    }

    @Test fun sourceFittingIgnoresTheMaskAndReturnsFromTheZoomedPlane() {
        val image = Size(200f, 100f)
        val anchor = galleryAnchor(source, visible, bar)!!
        assertEquals(Rect(10f, 20f, 170f, 100f), galleryFit(anchor.bounds, image))
        assertEquals(Rect(-160f, 170f, 640f, 570f),
            galleryFit(full, image, ImageTransform(2f, Offset(40f, -30f))))
        assertNull(GalleryOrigin().anchor())
    }

    @Test fun coveredOrDetachedImagesDoNotHaveAFlightTarget() {
        assertNull(galleryAnchor(source, visible, Rect(0f, 0f, 400f, 140f)))
        assertNull(galleryAnchor(source, Rect.Zero, null))
    }
}
