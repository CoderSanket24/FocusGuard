package com.sanketbotre.focusguard

import com.sanketbotre.focusguard.reconnaissance.TargetAppSignatures
import com.sanketbotre.focusguard.rules.InstagramReelsRule
import com.sanketbotre.focusguard.rules.LinkedInVideoRule
import com.sanketbotre.focusguard.rules.RuleRegistry
import com.sanketbotre.focusguard.rules.UiInspector
import com.sanketbotre.focusguard.rules.YouTubeShortsRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {

    private class FakeUiInspector(
        private val viewIds: Set<String> = emptySet(),
        private val fullScreenViewIds: Set<String> = viewIds,
        private val selectedViewIds: Set<String> = emptySet(),
        private val contentDescs: Set<String> = emptySet()
    ) : UiInspector {
        var contentDescQueried = false

        override fun findFirstPresentViewId(viewIds: Collection<String>): String? {
            return this.viewIds.firstOrNull { it in viewIds }
        }

        override fun findFirstFullScreenViewId(viewIds: Collection<String>): String? {
            return this.fullScreenViewIds.firstOrNull { it in viewIds }
        }

        override fun findFirstSelectedViewId(viewIds: Collection<String>): String? {
            return this.selectedViewIds.firstOrNull { it in viewIds }
        }

        override fun findFirstMatchingContentDescription(descriptions: Collection<String>): String? {
            contentDescQueried = true
            return contentDescs.firstOrNull { it in descriptions }
        }
    }

    @Test
    fun `RuleRegistry resolves supported apps and returns null for unknown packages`() {
        assertEquals(YouTubeShortsRule, RuleRegistry.getRuleForPackage("com.google.android.youtube"))
        assertEquals(InstagramReelsRule, RuleRegistry.getRuleForPackage("com.instagram.android"))
        assertEquals(LinkedInVideoRule, RuleRegistry.getRuleForPackage("com.linkedin.android"))
        assertNull(RuleRegistry.getRuleForPackage("com.android.chrome"))
        assertTrue(RuleRegistry.getSupportedPackages().containsAll(
            listOf("com.google.android.youtube", "com.instagram.android", "com.linkedin.android")
        ))
    }

    @Test
    fun `YouTubeShortsRule matches all verified player view IDs`() {
        for (playerId in TargetAppSignatures.YouTube.PLAYER_VIEW_IDS) {
            val inspector = FakeUiInspector(viewIds = setOf(playerId))
            val result = YouTubeShortsRule.evaluate(inspector)
            assertTrue("Expected match for $playerId", result.isMatch)
            assertEquals(playerId, result.matchedViewId)
            assertFalse("Should not traverse content descriptions when View ID matches", inspector.contentDescQueried)
        }
    }

    @Test
    fun `YouTubeShortsRule uses content-description fallback when player View ID is obfuscated`() {
        val inspector = FakeUiInspector(
            viewIds = setOf("com.google.android.youtube:id/obfuscated_123"),
            contentDescs = setOf("Sound used in this Short")
        )
        val result = YouTubeShortsRule.evaluate(inspector)

        assertTrue(result.isMatch)
        assertEquals("Sound used in this Short", result.matchedContentDesc)
        assertNull(result.matchedViewId)
    }

    @Test
    fun `YouTubeShortsRule ignores home shelf and skips fallback traversal when shelf guard is present`() {
        val inspector = FakeUiInspector(
            viewIds = setOf(
                "com.google.android.youtube:id/shorts_shelf",
                "com.google.android.youtube:id/rich_shelf_header_layout"
            ),
            contentDescs = setOf("Shorts player") // even if accidental label existed, shelf guard blocks
        )
        val result = YouTubeShortsRule.evaluate(inspector)

        assertFalse(result.isMatch)
        assertNotNull(result.guardViewId)
        assertFalse("Should skip content description traversal when shelf guard present", inspector.contentDescQueried)
    }

    @Test
    fun `YouTubeShortsRule ignores long-form video watch screen`() {
        val inspector = FakeUiInspector(
            viewIds = setOf(
                "com.google.android.youtube:id/watch_player",
                "com.google.android.youtube:id/player_view",
                "com.google.android.youtube:id/bottom_bar_container"
            ),
            contentDescs = setOf("Play video", "Enter fullscreen")
        )
        val result = YouTubeShortsRule.evaluate(inspector)
        assertFalse(result.isMatch)
    }

    @Test
    fun `LinkedInVideoRule matches immersive full-screen player IDs including vertical view pager`() {
        val pagerInspector = FakeUiInspector(
            viewIds = setOf(
                "com.linkedin.android:id/media_viewer_vertical_view_pager",
                "com.linkedin.android:id/home_bottom_bar",
                "com.linkedin.android:id/tab_video"
            )
        )
        val pagerResult = LinkedInVideoRule.evaluate(pagerInspector)
        assertTrue(pagerResult.isMatch)
        assertEquals("com.linkedin.android:id/media_viewer_vertical_view_pager", pagerResult.matchedViewId)

        val inspector = FakeUiInspector(
            viewIds = setOf("com.linkedin.android:id/immersive_video_container")
        )
        val result = LinkedInVideoRule.evaluate(inspector)

        assertTrue(result.isMatch)
        assertEquals("com.linkedin.android:id/immersive_video_container", result.matchedViewId)
    }

    @Test
    fun `LinkedInVideoRule ignores SDUI home feed and inline feed video previews`() {
        val sduiFeedInspector = FakeUiInspector(
            viewIds = setOf(
                "com.linkedin.android:id/sdui_compose_view",
                "sdui:lazyColumn",
                "com.linkedin.android:id/home_nav_item_fragment_container"
            )
        )
        assertFalse(LinkedInVideoRule.evaluate(sduiFeedInspector).isMatch)

        val inspector = FakeUiInspector(
            viewIds = setOf(
                "com.linkedin.android:id/media_viewer_video_player",
                "com.linkedin.android:id/feed_item_v2",
                "com.linkedin.android:id/home_bottom_nav"
            )
        )
        val result = LinkedInVideoRule.evaluate(inspector)

        assertFalse(result.isMatch)
        assertNotNull(result.guardViewId)
    }

    @Test
    fun `InstagramReelsRule matches full-screen Reels viewer IDs`() {
        val inspector = FakeUiInspector(
            viewIds = setOf(
                "com.instagram.android:id/clips_viewer_view_pager",
                "com.instagram.android:id/clips_video_container"
            )
        )
        val result = InstagramReelsRule.evaluate(inspector)

        assertTrue(result.isMatch)
        assertTrue(result.matchedViewId in TargetAppSignatures.Instagram.REELS_PLAYER_VIEW_IDS)
    }

    @Test
    fun `InstagramReelsRule ignores when non-Reels tab is selected or Reels is only an edge-peek`() {
        val homeSelectedWithReelsInTree = FakeUiInspector(
            viewIds = setOf(
                "com.instagram.android:id/feed_tab",
                "com.instagram.android:id/clips_viewer_view_pager"
            ),
            selectedViewIds = setOf("com.instagram.android:id/feed_tab")
        )
        val homeResult = InstagramReelsRule.evaluate(homeSelectedWithReelsInTree)
        assertFalse(homeResult.isMatch)
        assertEquals("com.instagram.android:id/feed_tab", homeResult.guardViewId)

        val edgePeekOnly = FakeUiInspector(
            viewIds = setOf("com.instagram.android:id/clips_viewer_view_pager"),
            fullScreenViewIds = emptySet()
        )
        assertFalse(InstagramReelsRule.evaluate(edgePeekOnly).isMatch)
    }

    @Test
    fun `InstagramReelsRule protects Stories, DMs, and Home Feed inline previews`() {
        val storiesInspector = FakeUiInspector(
            viewIds = setOf(
                "com.instagram.android:id/reel_viewer_root",
                "com.instagram.android:id/clips_video_container"
            )
        )
        assertFalse(InstagramReelsRule.evaluate(storiesInspector).isMatch)

        val dmInspector = FakeUiInspector(
            viewIds = setOf(
                "com.instagram.android:id/direct_inbox_container",
                "com.instagram.android:id/clips_video_container"
            )
        )
        assertFalse(InstagramReelsRule.evaluate(dmInspector).isMatch)

        val homeFeedInspector = FakeUiInspector(
            viewIds = setOf(
                "com.instagram.android:id/reels_tray_container",
                "com.instagram.android:id/main_feed_action_bar",
                "com.instagram.android:id/clips_video_container"
            )
        )
        assertFalse(InstagramReelsRule.evaluate(homeFeedInspector).isMatch)
    }
}
