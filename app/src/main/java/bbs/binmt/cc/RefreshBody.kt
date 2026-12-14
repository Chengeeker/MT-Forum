package bbs.binmt.cc

import androidx.compose.foundation.layout.*
import dev.chengeeker.refresh.ReadingRefresh
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

@Composable
fun RefreshBody(
    state: ForumState,
    modifier: Modifier,
    contentAlignment: Alignment,
    content: @Composable BoxScope.() -> Unit,
) {
    // Root pages keep their own pull state inside the pager, so a horizontal switch
    // cannot translate the newly selected page or the other retained tabs.
    if (state.screen == "home" && !state.isRoot)
        ForumRefresh(state, modifier, contentAlignment = contentAlignment, content = content)
    else Box(modifier, contentAlignment = contentAlignment, content = content)
}

@Composable
internal fun ForumRefresh(
    state: ForumState,
    modifier: Modifier,
    tab: Int? = null,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    val active = tab == null || state.tab == tab
    ReadingRefresh(
        isRefreshing = active && state.refreshing,
        onRefresh = { state.haptic(); state.refresh() },
        modifier = modifier,
        contentAlignment = contentAlignment,
        topInset = LocalContentTop.current,
        enabled = active && !state.busy && !state.writing,
        failed = state.error.isNotEmpty(),
        resetKey = if (active) tab ?: state.currentUrl else null,
        content = content,
    )
}
