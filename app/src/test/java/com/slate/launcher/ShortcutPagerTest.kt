package com.slate.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShortcutPagerTest {
    @Test
    fun onlySwipesTowardTheOtherPageNavigate() {
        assertEquals(ShortcutPage.LIBRARY, ShortcutPage.HOME.destination(Direction.LEFT))
        assertEquals(ShortcutPage.HOME, ShortcutPage.LIBRARY.destination(Direction.RIGHT))
        assertNull(ShortcutPage.HOME.destination(Direction.RIGHT))
        assertNull(ShortcutPage.LIBRARY.destination(Direction.LEFT))
        for (page in ShortcutPage.entries) {
            assertNull(page.destination(Direction.UP))
            assertNull(page.destination(Direction.DOWN))
        }
    }

    @Test
    fun shortAndMostlyVerticalMotionNeverNavigates() {
        assertEquals(Direction.LEFT, horizontalPageDirection(-80f, 20f, 48))
        assertEquals(Direction.RIGHT, horizontalPageDirection(80f, -20f, 48))
        assertNull(horizontalPageDirection(47f, 0f, 48))
        assertNull(horizontalPageDirection(80f, 60f, 48))
        assertNull(horizontalPageDirection(0f, 90f, 48))
    }
}
