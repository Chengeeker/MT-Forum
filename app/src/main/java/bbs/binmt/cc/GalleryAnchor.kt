package bbs.binmt.cc

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

internal data class GalleryAnchor(val bounds: Rect, val visible: Rect, val obscured: Float = 0f) {
    val retainedHeight: Float get() = if (obscured > 0f) visible.top - bounds.top else 0f

    // Travel on the full image plane. Reveal the portion above the bar only on the fullscreen
    // half of the flight. Reversing at any progress must produce exactly the same clip.
    fun clipTo(destination: Rect, fraction: Float): Rect {
        val clip = lerp(visible, destination, fraction)
        if (obscured == 0f) return clip
        val imageTop = clip.top - obscured * (1f - fraction)
        val t = (fraction * 2f - 1f).coerceIn(0f, 1f)
        val edge = visible.top + minOf(0f, destination.top - visible.top) * t * t * (3f - 2f * t)
        val top = maxOf(imageTop, edge).coerceAtMost(clip.bottom)
        return Rect(clip.left, top, clip.right, clip.bottom)
    }
}

internal fun galleryAnchor(bounds: Rect, visible: Rect, header: Rect?): GalleryAnchor? {
    if (bounds.isEmpty || visible.isEmpty) return null
    // Only the page's top overlay can mask the upper edge. Ancestor clipping still applies.
    if (header == null || header.isEmpty || header.top > visible.top || header.bottom <= visible.top ||
        header.left >= visible.right || header.right <= visible.left
    ) return GalleryAnchor(bounds, visible)
    if (header.bottom >= visible.bottom) return null
    return GalleryAnchor(bounds, Rect(visible.left, header.bottom, visible.right, visible.bottom),
        header.bottom - visible.top)
}

private fun LayoutCoordinates.visibleOnScreen(): Rect? {
    if (!isAttached) return null
    val screen = positionOnScreen().takeIf { it.isSpecified } ?: return null
    return boundsInWindow().translate(screen - positionInWindow())
}

@Composable
internal fun Modifier.galleryHeader(): Modifier {
    val page = LocalBackdrop.current ?: return this
    // Inside the immersion placement modifier, so a translated bar has its actual screen bounds.
    return onPlaced { page.galleryHeader = it }
}

private fun LayoutCoordinates.anchorInPage(page: Backdrop?): GalleryAnchor? {
    if (!isAttached) return null
    val position = positionOnScreen().takeIf { it.isSpecified } ?: return null
    val bounds = Rect(position, Size(size.width.toFloat(), size.height.toFloat()))
    val visible = boundsInWindow().translate(position - positionInWindow())
    return galleryAnchor(bounds, visible, page?.galleryHeader?.visibleOnScreen())
}

internal fun GraphicsLayerScope.showGallerySource(cover: GalleryAnchor?) {
    val strip = cover?.retainedHeight ?: 0f
    alpha = if (cover != null && strip <= 0f) 0f else 1f
    clip = strip > 0f
    shape = if (strip > 0f) HeaderStrip(strip) else RectangleShape
}

private class HeaderStrip(private val height: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rectangle(Rect(0f, 0f, size.width, height.coerceIn(0f, size.height)))
}

class GalleryOrigin {
    internal var coordinates: LayoutCoordinates? = null
    internal var page: Backdrop? = null
    internal var bitmap: ImageBitmap? = null
    internal var cover by mutableStateOf<GalleryAnchor?>(null)
    internal fun anchor() = coordinates?.anchorInPage(page)
}

@Composable
internal fun Modifier.gallerySource(source: GalleryOrigin): Modifier {
    val page = LocalBackdrop.current
    return onGloballyPositioned {
        source.coordinates = it
        source.page = page
    }.graphicsLayer { showGallerySource(source.cover) }
}

internal fun galleryFit(bounds: Rect, pixels: Size, transform: ImageTransform = ImageTransform()): Rect {
    val scale = minOf(bounds.width / pixels.width, bounds.height / pixels.height) * transform.scale
    val size = pixels * scale
    return Rect(bounds.center + transform.offset - Offset(size.width / 2, size.height / 2), size)
}
