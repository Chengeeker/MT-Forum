package bbs.binmt.cc

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import kotlin.math.roundToInt

internal data class ReadingPanes(val list: Dp, val detail: Dp)

internal fun readingPanes(
    width: Dp, height: Dp, start: Dp = 0.dp, end: Dp = 0.dp,
    hingeLeft: Dp? = null, hingeRight: Dp? = null,
): ReadingPanes? {
    if (width < 840.dp || height < 480.dp || width <= height) return null
    val available = width - start - end
    val list = if (hingeLeft != null) hingeLeft - start - 8.dp else (available * .41f).coerceAtMost(560.dp)
    val detail = if (hingeRight != null) width - end - hingeRight - 8.dp else available - list - 16.dp
    if (list < 300.dp || detail < 400.dp) return null
    return ReadingPanes(list, detail)
}

// Use the window rather than IME-reduced content height. Only a physical split
// or occlusion constrains the pane boundary on an unfolded display.
@Composable
internal fun currentReadingPanes(): ReadingPanes? {
    val activity = LocalActivity.current
    val size = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val insets = WindowInsets.safeDrawing
    val info = if (activity == null) null else remember(activity) {
        WindowInfoTracker.getOrCreate(activity).windowLayoutInfo(activity)
    }.collectAsState(initial = null).value
    val hinge = info?.displayFeatures?.filterIsInstance<FoldingFeature>()?.firstOrNull {
        it.isSeparating || it.occlusionType == FoldingFeature.OcclusionType.FULL
    }
    if (hinge?.orientation == FoldingFeature.Orientation.HORIZONTAL) return null
    return with(density) {
        readingPanes(
            size.width.toDp(), size.height.toDp(),
            insets.getLeft(density, direction).toDp(), insets.getRight(density, direction).toDp(),
            hinge?.bounds?.left?.toDp(), hinge?.bounds?.right?.toDp(),
        )
    }
}

// Measure the original list and its own bottom bar together through a transition.
internal fun Modifier.readingWidth(width: Dp, expansion: () -> Float) = layout { measurable, constraints ->
    val full = constraints.maxWidth
    val single = width.roundToPx().coerceIn(0, full)
    val target = single + ((full - single) * expansion().coerceIn(0f, 1f)).roundToInt()
    val child = measurable.measure(constraints.copy(minWidth = target, maxWidth = target))
    layout(target, child.height) { child.place(0, 0) }
}
