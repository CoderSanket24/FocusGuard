package com.sanketbotre.focusguard.rules

import com.sanketbotre.focusguard.reconnaissance.TargetAppSignatures

/**
 * Detects Instagram's vertical Reels (Clips) feed while protecting Stories (`reel_viewer_root`),
 * Direct Messages, and standard Home Feed posts from false exits.
 */
object InstagramReelsRule : AppRule {

    override val packageName: String = TargetAppSignatures.Instagram.PACKAGE_NAME
    override val appName: String = "Instagram"
    override val prefKey: String = "block_instagram"
    override val targetDescription: String =
        "Blocks Instagram Reels vertical feed while keeping Posts, Stories, Search, and DMs untouched."

    private const val STORIES_VIEWER_ID = "com.instagram.android:id/reel_viewer_root"
    private const val DIRECT_INBOX_ID = "com.instagram.android:id/direct_inbox_container"

    override fun evaluate(inspector: UiInspector): RuleMatchResult {
        val selectedNonReelsTab = inspector.findFirstSelectedViewId(
            TargetAppSignatures.Instagram.NON_REELS_TAB_IDS
        )
        if (selectedNonReelsTab != null) {
            return RuleMatchResult(
                isMatch = false,
                packageName = packageName,
                guardViewId = selectedNonReelsTab,
                reason = "Safe: Non-Reels Instagram tab active ($selectedNonReelsTab), ignoring"
            )
        }

        val fullScreenReelsId = inspector.findFirstFullScreenViewId(
            TargetAppSignatures.Instagram.FULLSCREEN_REELS_VIEWER_IDS
        )
        val nonFullscreenPlayerIds = TargetAppSignatures.Instagram.REELS_PLAYER_VIEW_IDS -
            TargetAppSignatures.Instagram.FULLSCREEN_REELS_VIEWER_IDS
        val reelsId = fullScreenReelsId ?: inspector.findFirstPresentViewId(nonFullscreenPlayerIds)
        if (reelsId == null) {
            return RuleMatchResult(
                isMatch = false,
                packageName = packageName,
                reason = "No Instagram Reels player detected"
            )
        }

        val guardId = inspector.findFirstPresentViewId(TargetAppSignatures.Instagram.FEED_GUARD_IDS)
        if (guardId != null) {
            val isProtectedScreen = guardId == STORIES_VIEWER_ID || guardId == DIRECT_INBOX_ID
            val isInlineFeedOnly = reelsId !in TargetAppSignatures.Instagram.FULLSCREEN_REELS_VIEWER_IDS
            if (isProtectedScreen || isInlineFeedOnly) {
                return RuleMatchResult(
                    isMatch = false,
                    packageName = packageName,
                    guardViewId = guardId,
                    reason = "Safe: Instagram Stories, DMs, or Home Feed active ($guardId), ignoring"
                )
            }
        }

        return RuleMatchResult(
            isMatch = true,
            packageName = packageName,
            matchedViewId = reelsId,
            reason = "Instagram Reels viewer detected via resource-id: $reelsId"
        )
    }
}
