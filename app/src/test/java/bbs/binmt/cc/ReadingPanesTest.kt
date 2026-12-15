package bbs.binmt.cc

import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Test

class ReadingPanesTest {
    @Test fun listAndDetailRequireLandscapeAndRoomForBothPanes() {
        assertNull(readingPanes(839.dp, 600.dp))
        assertNull(readingPanes(900.dp, 479.dp))
        assertNull(readingPanes(900.dp, 900.dp))
        assertNull(readingPanes(1024.dp, 1366.dp))
        assertNull(readingPanes(840.dp, 480.dp, start = 140.dp))
        val layout = checkNotNull(readingPanes(840.dp, 480.dp))
        assertTrue(layout.list >= 300.dp)
        assertTrue(layout.detail >= 400.dp)
        assertEquals(840f, (layout.list + layout.detail + 16.dp).value, .01f)
    }

    @Test fun respectsSeparatingHingeAndBothSystemInsets() {
        assertNull(readingPanes(1024.dp, 768.dp, hingeLeft = 300.dp, hingeRight = 312.dp))
        assertNull(readingPanes(1024.dp, 768.dp, hingeLeft = 620.dp, hingeRight = 632.dp))
        val panes = readingPanes(1024.dp, 768.dp, 16.dp, 24.dp, 500.dp, 524.dp)
        assertEquals(ReadingPanes(476.dp, 468.dp), panes)
    }

    @Test fun listKeepsTheFirstLinkPerTopicAndExcludesActions() {
        val previous = ReadingSource("history", "History", "7", null, listOf(
            Link("one", "$ORIGIN/thread-7-1-1.html"),
            Link("two", "$ORIGIN/forum.php?mod=viewthread&tid=7"),
            Link("reply", "$ORIGIN/forum.php?mod=post&action=reply&tid=9"),
            Link("other", "$ORIGIN/thread-8-1-1.html"),
        ))
        assertEquals(listOf("7", "8"), previous.topics().map { it.first })
    }
}
