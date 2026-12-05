package com.sanketbotre.focusguard

import com.sanketbotre.focusguard.reconnaissance.TargetAppSignatures
import com.sanketbotre.focusguard.reconnaissance.UiHierarchyAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UiHierarchyAnalyzerTest {

    private fun loadFixture(filename: String): String {
        val resourceStream = javaClass.classLoader?.getResourceAsStream("fixtures/$filename")
        if (resourceStream != null) {
            return resourceStream.bufferedReader().use { it.readText() }
        }
        val fallbackFile = File("src/test/resources/fixtures/$filename")
        assertTrue("Fixture file $filename must exist", fallbackFile.exists())
        return fallbackFile.readText()
    }

    @Test
    fun `parseDumpXml parses nodes and extracts attributes correctly`() {
        val xml = """
            <hierarchy>
                <node resource-id="test:id/container" content-desc="Player" class="android.widget.FrameLayout" package="com.test" text="Hello" />
            </hierarchy>
        """.trimIndent()

        val nodes = UiHierarchyAnalyzer.parseDumpXml(xml)
        assertEquals(1, nodes.size)
        assertEquals("test:id/container", nodes[0].resourceId)
        assertEquals("Player", nodes[0].contentDesc)
        assertEquals("android.widget.FrameLayout", nodes[0].className)
        assertEquals("com.test", nodes[0].packageName)
        assertEquals("Hello", nodes[0].text)
    }

    @Test
    fun `analyze correctly identifies YouTube Shorts player from dump`() {
        val xml = loadFixture("youtube_shorts_player.xml")
        val nodes = UiHierarchyAnalyzer.parseDumpXml(xml)
        assertTrue(nodes.isNotEmpty())

        val result = UiHierarchyAnalyzer.analyze(nodes)
        assertTrue("YouTube Shorts player should be detected as target player", result.isTargetPlayer)
        assertEquals(TargetAppSignatures.YouTube.PACKAGE_NAME, result.matchedPackage)
        assertTrue(
            "Matched ID must be a verified YouTube player ID",
            result.matchedPlayerId in TargetAppSignatures.YouTube.PLAYER_VIEW_IDS
        )
    }

    @Test
    fun `analyze rejects YouTube Home Feed horizontal shelf to prevent false exits`() {
        val xml = loadFixture("youtube_home_shelf.xml")
        val nodes = UiHierarchyAnalyzer.parseDumpXml(xml)
        assertTrue(nodes.isNotEmpty())

        val result = UiHierarchyAnalyzer.analyze(nodes)
        assertFalse("YouTube Home Feed shelf must NOT trigger an automated exit", result.isTargetPlayer)
        assertEquals(TargetAppSignatures.YouTube.PACKAGE_NAME, result.matchedPackage)
        assertNotNull(result.detectedShelfGuardId)
        assertTrue(result.reason.contains("shelf", ignoreCase = true))
    }

    @Test
    fun `analyze correctly identifies LinkedIn immersive video player`() {
        val xml = loadFixture("linkedin_video_player.xml")
        val nodes = UiHierarchyAnalyzer.parseDumpXml(xml)
        assertTrue(nodes.isNotEmpty())

        val result = UiHierarchyAnalyzer.analyze(nodes)
        assertTrue("LinkedIn immersive video viewer must be detected", result.isTargetPlayer)
        assertEquals(TargetAppSignatures.LinkedIn.PACKAGE_NAME, result.matchedPackage)
        assertTrue(
            "Matched ID must be a verified LinkedIn player ID",
            result.matchedPlayerId in TargetAppSignatures.LinkedIn.VIDEO_PLAYER_VIEW_IDS
        )
    }

    @Test
    fun `analyze ignores LinkedIn home feed post previews to allow normal browsing`() {
        val xml = loadFixture("linkedin_home_feed.xml")
        val nodes = UiHierarchyAnalyzer.parseDumpXml(xml)
        assertTrue(nodes.isNotEmpty())

        val result = UiHierarchyAnalyzer.analyze(nodes)
        assertFalse("LinkedIn normal feed scrolling must NOT trigger an automated exit", result.isTargetPlayer)
        assertEquals(TargetAppSignatures.LinkedIn.PACKAGE_NAME, result.matchedPackage)
        assertTrue(result.reason.contains("feed", ignoreCase = true))
    }

    @Test
    fun `analyze detects live LinkedIn Video tab vertical ViewPager`() {
        val xml = loadFixture("linkedin_video_tab.xml")
        val nodes = UiHierarchyAnalyzer.parseDumpXml(xml)
        assertTrue(nodes.isNotEmpty())

        val result = UiHierarchyAnalyzer.analyze(nodes)
        assertTrue("LinkedIn Video tab ViewPager must be detected", result.isTargetPlayer)
        assertEquals(TargetAppSignatures.LinkedIn.PACKAGE_NAME, result.matchedPackage)
        assertTrue(result.matchedPlayerId in TargetAppSignatures.LinkedIn.VIDEO_PLAYER_VIEW_IDS)
    }

    @Test
    fun `analyze ignores live LinkedIn SDUI Home feed`() {
        val xml = loadFixture("linkedin_sdui_home_feed.xml")
        val nodes = UiHierarchyAnalyzer.parseDumpXml(xml)
        assertTrue(nodes.isNotEmpty())

        val result = UiHierarchyAnalyzer.analyze(nodes)
        assertFalse("LinkedIn SDUI Home feed must NOT trigger automated exit", result.isTargetPlayer)
    }

    @Test
    fun `analyze detects Instagram Reels viewer while preserving Stories and Home Feed`() {
        val reelsNodes = UiHierarchyAnalyzer.parseDumpXml(loadFixture("instagram_reels_viewer.xml"))
        val reelsResult = UiHierarchyAnalyzer.analyze(reelsNodes)
        assertTrue(reelsResult.isTargetPlayer)
        assertEquals(TargetAppSignatures.Instagram.PACKAGE_NAME, reelsResult.matchedPackage)

        val storiesNodes = UiHierarchyAnalyzer.parseDumpXml(loadFixture("instagram_stories_viewer.xml"))
        assertFalse(UiHierarchyAnalyzer.analyze(storiesNodes).isTargetPlayer)

        val feedNodes = UiHierarchyAnalyzer.parseDumpXml(loadFixture("instagram_home_feed.xml"))
        assertFalse(UiHierarchyAnalyzer.analyze(feedNodes).isTargetPlayer)
    }

    @Test
    fun `analyze ignores cached offscreen Instagram Reels tab when Home tab is active`() {
        val cachedHomeNodes = UiHierarchyAnalyzer.parseDumpXml(
            loadFixture("instagram_home_cached_reels.xml")
        )
        val result = UiHierarchyAnalyzer.analyze(cachedHomeNodes)
        assertFalse(
            "Off-screen cached clips_viewer_view_pager on Home feed must not trigger Back",
            result.isTargetPlayer
        )
        assertEquals(TargetAppSignatures.Instagram.PACKAGE_NAME, result.matchedPackage)
    }

    @Test
    fun `analyze detects active Explore Reel even when cached offscreen Home nodes exist`() {
        val exploreReelNodes = UiHierarchyAnalyzer.parseDumpXml(
            loadFixture("instagram_explore_reel_viewer.xml")
        )
        val result = UiHierarchyAnalyzer.analyze(exploreReelNodes)
        assertTrue(
            "Visible full-screen Explore Reel must still trigger Back even with off-screen Home feed",
            result.isTargetPlayer
        )
        assertEquals(TargetAppSignatures.Instagram.PACKAGE_NAME, result.matchedPackage)
        assertEquals("com.instagram.android:id/clips_viewer_view_pager", result.matchedPlayerId)
    }

    @Test
    fun `analyze handles empty or blank dump gracefully`() {
        val emptyNodes = UiHierarchyAnalyzer.parseDumpXml("")
        val result = UiHierarchyAnalyzer.analyze(emptyNodes)
        assertFalse(result.isTargetPlayer)
        assertEquals("Empty UI hierarchy", result.reason)
    }
}
