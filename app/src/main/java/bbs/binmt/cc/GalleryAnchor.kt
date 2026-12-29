package bbs.binmt.cc

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.*

internal fun galleryChromeAlpha(scrim: Float): Float {
    val t = (scrim / 0.6f).coerceIn(0f, 1f)
    return 1f - t * t * (3f - 2f * t)
}

@Composable
internal fun Modifier.galleryChromeFade(): Modifier {
    val backdrop = LocalBackdrop.current ?: return this
    return graphicsLayer { alpha = galleryChromeAlpha(backdrop.galleryScrim) }
}

internal data class GalleryAnchor(val bounds: Rect, val visible: Rect, val obscured: Float = 0f) {
    val retainedHeight: Float get() = 0f

    fun clipTo(destination: Rect, fraction: Float): Rect = lerp(visible, destination, fraction)
}

internal fun galleryAnchor(bounds: Rect, visible: Rect, header: Rect? = null): GalleryAnchor? {
    if (bounds.isEmpty || visible.isEmpty) return null
    return GalleryAnchor(bounds, visible)
}

@Composable
internal fun Modifier.galleryHeader(): Modifier {
    val page = LocalBackdrop.current ?: return this
    return onPlaced { page.galleryHeader = it }
}

private fun LayoutCoordinates.anchorInPage(): GalleryAnchor? {
    if (!isAttached) return null
    val position = positionInRoot()
    val bounds = Rect(position, Size(size.width.toFloat(), size.height.toFloat()))
    val visible = boundsInRoot()
    return galleryAnchor(bounds, visible)
}

internal fun GraphicsLayerScope.showGallerySource(cover: GalleryAnchor?) {
    alpha = if (cover != null) 0f else 1f
}

class GalleryOrigin {
    internal var coordinates: LayoutCoordinates? = null
    internal var page: Backdrop? = null
    internal var bitmap: ImageBitmap? = null
    internal var cover by mutableStateOf<GalleryAnchor?>(null)
    internal fun anchor() = coordinates?.anchorInPage()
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
