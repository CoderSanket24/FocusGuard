package com.sanketbotre.focusguard

import com.sanketbotre.focusguard.engine.NodeBoundsVisibility
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NodeBoundsVisibilityTest {

    @Test
    fun `offscreen right and left ViewPager bounds are rejected as invisible`() {
        // Right offscreen clipped: bounds=[1080,120][1080,2184] (width = 0)
        assertFalse(
            NodeBoundsVisibility.isVisibleOnScreen(
                isVisibleToUser = true,
                nodeLeft = 1080,
                nodeTop = 120,
                nodeRight = 1080,
                nodeBottom = 2184,
                rootLeft = 0,
                rootTop = 0,
                rootRight = 1080,
                rootBottom = 2400
            )
        )

        // Left offscreen clipped: bounds=[0,120][-1080,2352] (width = -1080)
        assertFalse(
            NodeBoundsVisibility.isVisibleOnScreen(
                isVisibleToUser = true,
                nodeLeft = 0,
                nodeTop = 120,
                nodeRight = -1080,
                nodeBottom = 2352,
                rootLeft = 0,
                rootTop = 0,
                rootRight = 1080,
                rootBottom = 2400
            )
        )

        // Inverted right-edge UFI button: bounds=[2004,850][1080,982]
        assertFalse(
            NodeBoundsVisibility.isVisibleOnScreen(
                isVisibleToUser = true,
                nodeLeft = 2004,
                nodeTop = 850,
                nodeRight = 1080,
                nodeBottom = 982,
                rootLeft = 0,
                rootTop = 0,
                rootRight = 1080,
                rootBottom = 2400
            )
        )
    }

    @Test
    fun `isVisibleToUser false is always rejected even with valid bounds`() {
        assertFalse(
            NodeBoundsVisibility.isVisibleOnScreen(
                isVisibleToUser = false,
                nodeLeft = 0,
                nodeTop = 120,
                nodeRight = 1080,
                nodeBottom = 2184,
                rootLeft = 0,
                rootTop = 0,
                rootRight = 1080,
                rootBottom = 2400
            )
        )
    }

    @Test
    fun `active full-screen viewer matches while horizontal edge-peek does not`() {
        assertTrue(
            NodeBoundsVisibility.isFullScreenOnScreen(
                isVisibleToUser = true,
                nodeLeft = 0,
                nodeTop = 120,
                nodeRight = 1080,
                nodeBottom = 2184,
                rootLeft = 0,
                rootTop = 0,
                rootRight = 1080,
                rootBottom = 2400
            )
        )

        // 20px edge-peek on Home swipe does not count as full-screen Reels
        assertFalse(
            NodeBoundsVisibility.isFullScreenOnScreen(
                isVisibleToUser = true,
                nodeLeft = 1060,
                nodeTop = 120,
                nodeRight = 1080,
                nodeBottom = 2184,
                rootLeft = 0,
                rootTop = 0,
                rootRight = 1080,
                rootBottom = 2400
            )
        )
    }
}
