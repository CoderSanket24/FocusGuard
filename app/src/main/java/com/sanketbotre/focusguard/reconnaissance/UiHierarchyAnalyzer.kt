package com.sanketbotre.focusguard.reconnaissance

import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory

data class DumpNode(
    val resourceId: String,
    val contentDesc: String,
    val className: String,
    val packageName: String,
    val text: String
)

data class AnalysisResult(
    val isTargetPlayer: Boolean,
    val matchedPackage: String? = null,
    val matchedPlayerId: String? = null,
    val detectedShelfGuardId: String? = null,
    val reason: String
)

object UiHierarchyAnalyzer {

    /**
     * Parses a UI Automator XML dump string into a flat list of DumpNode elements.
     */
    fun parseDumpXml(xmlContent: String): List<DumpNode> {
        if (xmlContent.isBlank()) return emptyList()

        val factory = DocumentBuilderFactory.newInstance()
        val builder = factory.newDocumentBuilder()
        val doc = builder.parse(InputSource(StringReader(xmlContent)))
        val nodeList = doc.getElementsByTagName("node")

        val result = mutableListOf<DumpNode>()
        for (i in 0 until nodeList.length) {
            val item = nodeList.item(i)
            if (item.nodeType == Node.ELEMENT_NODE) {
                val element = item as Element
                result.add(
                    DumpNode(
                        resourceId = element.getAttribute("resource-id").orEmpty(),
                        contentDesc = element.getAttribute("content-desc").orEmpty(),
                        className = element.getAttribute("class").orEmpty(),
                        packageName = element.getAttribute("package").orEmpty(),
                        text = element.getAttribute("text").orEmpty()
                    )
                )
            }
        }
        return result
    }

    /**
     * Analyzes extracted nodes against target app signatures (YouTube and LinkedIn).
     * Strictly differentiates vertical players from feed shelves.
     */
    fun analyze(nodes: List<DumpNode>): AnalysisResult {
        if (nodes.isEmpty()) {
            return AnalysisResult(
                isTargetPlayer = false,
                reason = "Empty UI hierarchy"
            )
        }

        val allIds = nodes.map { it.resourceId }.filter { it.isNotBlank() }.toSet()
        val allContentDescs = nodes.map { it.contentDesc }.filter { it.isNotBlank() }.toSet()

        // 1. Evaluate YouTube
        val ytShelfId = allIds.firstOrNull { it in TargetAppSignatures.YouTube.SHELF_GUARD_IDS }
        val ytPlayerId = allIds.firstOrNull { it in TargetAppSignatures.YouTube.PLAYER_VIEW_IDS }
        val ytContentDesc = allContentDescs.firstOrNull { it in TargetAppSignatures.YouTube.PLAYER_CONTENT_DESCRIPTIONS }

        if (ytPlayerId != null) {
            // Check if this dump is actually just a home feed shelf
            if (ytShelfId != null && ytPlayerId != "com.google.android.youtube:id/reel_recycler") {
                return AnalysisResult(
                    isTargetPlayer = false,
                    matchedPackage = TargetAppSignatures.YouTube.PACKAGE_NAME,
                    detectedShelfGuardId = ytShelfId,
                    reason = "Protected by shelf guard: View belongs to horizontal feed shelf ($ytShelfId), not full-screen player"
                )
            }
            return AnalysisResult(
                isTargetPlayer = true,
                matchedPackage = TargetAppSignatures.YouTube.PACKAGE_NAME,
                matchedPlayerId = ytPlayerId,
                reason = "YouTube Shorts player detected via resource-id: $ytPlayerId"
            )
        }

        // Secondary YouTube heuristic: Content Description
        if (ytContentDesc != null && ytShelfId == null) {
            return AnalysisResult(
                isTargetPlayer = true,
                matchedPackage = TargetAppSignatures.YouTube.PACKAGE_NAME,
                reason = "YouTube Shorts player detected via heuristic content-desc: $ytContentDesc"
            )
        }

        if (ytShelfId != null) {
            return AnalysisResult(
                isTargetPlayer = false,
                matchedPackage = TargetAppSignatures.YouTube.PACKAGE_NAME,
                detectedShelfGuardId = ytShelfId,
                reason = "Safe: YouTube horizontal Shorts shelf present on main feed, ignoring"
            )
        }

        // 2. Evaluate LinkedIn
        val lnVideoId = allIds.firstOrNull { it in TargetAppSignatures.LinkedIn.VIDEO_PLAYER_VIEW_IDS }
        val lnFeedId = allIds.firstOrNull { it in TargetAppSignatures.LinkedIn.FEED_GUARD_IDS }

        if (lnVideoId != null) {
            // Ensure this is the dedicated immersive player rather than standard inline feed item
            if (lnFeedId != null && lnVideoId == "com.linkedin.android:id/media_viewer_video_player") {
                // If the entire home feed navigation is present, check if it's immersive or inline preview
                val hasBottomNav = allIds.contains("com.linkedin.android:id/home_bottom_nav")
                if (hasBottomNav) {
                    return AnalysisResult(
                        isTargetPlayer = false,
                        matchedPackage = TargetAppSignatures.LinkedIn.PACKAGE_NAME,
                        detectedShelfGuardId = lnFeedId,
                        reason = "Safe: LinkedIn inline feed video preview on home feed, not full-screen video viewer"
                    )
                }
            }
            return AnalysisResult(
                isTargetPlayer = true,
                matchedPackage = TargetAppSignatures.LinkedIn.PACKAGE_NAME,
                matchedPlayerId = lnVideoId,
                reason = "LinkedIn immersive video viewer detected via resource-id: $lnVideoId"
            )
        }

        return AnalysisResult(
            isTargetPlayer = false,
            reason = "No target short-form video players matched"
        )
    }
}
