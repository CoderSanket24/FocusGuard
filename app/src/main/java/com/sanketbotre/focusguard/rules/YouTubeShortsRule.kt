package com.sanketbotre.focusguard.rules

import com.sanketbotre.focusguard.reconnaissance.TargetAppSignatures

/**
 * Detects YouTube's full-screen vertical Shorts player while safely ignoring
 * horizontal Shorts recommendation shelves on Home, Subscriptions, or Search feeds.
 */
object YouTubeShortsRule : AppRule {

    override val packageName: String = TargetAppSignatures.YouTube.PACKAGE_NAME
    override val appName: String = "YouTube"
    override val prefKey: String = "block_youtube"
    override val targetDescription: String =
        "Blocks full-screen vertical Shorts player while keeping Home, Search, and long-form videos untouched."

    private const val REEL_RECYCLER_ID = "com.google.android.youtube:id/reel_recycler"

    override fun evaluate(inspector: UiInspector): RuleMatchResult {
        val shelfId = inspector.findFirstPresentViewId(TargetAppSignatures.YouTube.SHELF_GUARD_IDS)
        val playerId = inspector.findFirstPresentViewId(TargetAppSignatures.YouTube.PLAYER_VIEW_IDS)

        if (playerId != null) {
            if (shelfId != null && playerId != REEL_RECYCLER_ID) {
                return RuleMatchResult(
                    isMatch = false,
                    packageName = packageName,
                    guardViewId = shelfId,
                    reason = "Protected by shelf guard: View belongs to horizontal feed shelf ($shelfId), not full-screen player"
                )
            }
            return RuleMatchResult(
                isMatch = true,
                packageName = packageName,
                matchedViewId = playerId,
                reason = "YouTube Shorts player detected via resource-id: $playerId"
            )
        }

        if (shelfId != null) {
            return RuleMatchResult(
                isMatch = false,
                packageName = packageName,
                guardViewId = shelfId,
                reason = "Safe: YouTube horizontal Shorts shelf present on main feed, ignoring"
            )
        }

        val contentDesc = inspector.findFirstMatchingContentDescription(
            TargetAppSignatures.YouTube.PLAYER_CONTENT_DESCRIPTIONS
        )
        if (contentDesc != null) {
            return RuleMatchResult(
                isMatch = true,
                packageName = packageName,
                matchedContentDesc = contentDesc,
                reason = "YouTube Shorts player detected via heuristic content-desc: $contentDesc"
            )
        }

        return RuleMatchResult(
            isMatch = false,
            packageName = packageName,
            reason = "No YouTube Shorts player detected"
        )
    }
}
