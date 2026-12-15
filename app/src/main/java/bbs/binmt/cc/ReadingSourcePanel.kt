package bbs.binmt.cc

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.chengeeker.refresh.ReadingRefresh
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal data class ReadingSource(
    val url: String,
    val title: String,
    val selected: String,
    val page: Page?,
    val recent: List<Link> = emptyList(),
) {
    fun topics(): List<Pair<String, Link>> {
        val links = if (page == null) recent else page.hot + page.links + page.latest
        return links.mapNotNull { link ->
            if (!readOnlyPage(link.url)) null else threadId(link.url)?.let { it to link }
        }.distinctBy { it.first }
    }
}

@Composable
internal fun ReadingSourcePanel(
    state: ForumState,
    source: ReadingSource,
    scroll: LazyListState,
    background: Color,
    modifier: Modifier,
    open: (String) -> Unit,
) {
    val backdrop = rememberBackdrop(background)
    val colors = MaterialTheme.colorScheme
    val topics = remember(source.page, source.recent) { source.topics() }
    val entries = if (topics.any { it.first == source.selected }) topics else
        listOf(source.selected to Link(state.page?.title ?: "当前主题", state.currentUrl)) + topics
    val scope = rememberCoroutineScope()
    var loading by remember(source.url) { mutableStateOf(false) }
    var failure by remember(source.url) { mutableStateOf("") }
    val refreshable = source.page != null && readOnlyPage(source.url)
    fun request(append: Boolean) {
        if (loading || !refreshable || state.writing) return
        loading = true
        failure = ""
        scope.launch {
            try {
                state.loadReadingSource(source, append)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                failure = error.message ?: "读取帖子列表失败"
            } finally {
                loading = false
            }
        }
    }
    LaunchedEffect(source.url, source.selected) {
        val index = entries.indexOfFirst { it.first == source.selected }
        if (index >= 0 && scroll.layoutInfo.visibleItemsInfo.none { it.index == index })
            scroll.scrollToItem(index)
    }
    CompositionLocalProvider(LocalBackdrop provides backdrop) {
        Box(modifier.background(background)) {
            val showBar = WindowInsets.ime.getBottom(LocalDensity.current) == 0
            val bottom = if (showBar) 88.dp else 12.dp
            Column(Modifier.fillMaxSize().captureBackdrop(backdrop).statusBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(source.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (refreshable) IconButton(onClick = { request(false) }, enabled = !loading && !state.writing) {
                        Icon(Icons.Outlined.Refresh, "刷新帖子列表")
                    }
                }
                if (failure.isNotEmpty()) Text(failure, Modifier.padding(horizontal = 14.dp), color = colors.error)
                ReadingRefresh(
                    modifier = Modifier.weight(1f),
                    isRefreshing = loading,
                    onRefresh = { request(false) },
                    topInset = 0.dp,
                    enabled = refreshable && !loading && !state.writing,
                    failed = failure.isNotEmpty(),
                    resetKey = source.url,
                ) {
                    LazyColumn(
                        Modifier.fillMaxSize().smoothFeedTail(scroll), state = scroll,
                        contentPadding = PaddingValues(bottom = bottom + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
                    ) {
                        items(entries, key = { it.first }) { (id, link) ->
                            val active = id == source.selected
                            Column(Modifier.fillMaxWidth()
                                .background(if (active) colors.secondaryContainer else background)
                                .semantics { selected = active }.padding(horizontal = 12.dp)) {
                                if (active) Text("正在阅读", Modifier.padding(top = 8.dp),
                                    color = colors.onSecondaryContainer, style = MaterialTheme.typography.labelMedium)
                                ThreadRow(link) { url ->
                                    if (url == link.url) state.selectReadingThread(url) else open(url)
                                }
                            }
                        }
                        if (refreshable && source.page?.next != null) item {
                            TextButton(onClick = { request(true) }, enabled = !loading && !state.writing,
                                modifier = Modifier.fillMaxWidth()) { Text("加载更多帖子") }
                        }
                    }
                }
            }
            if (showBar) ForumNavigation(state, Modifier.align(Alignment.BottomCenter))
        }
    }
}
