package com.sanketbotre.focusguard.rules

import com.sanketbotre.focusguard.reconnaissance.TargetAppSignatures

/**
 * Detects LinkedIn's full-screen vertical immersive video feed while preserving
 * normal feed browsing and inline post video previews.
 */
object LinkedInVideoRule : AppRule {

    override val packageName: String = TargetAppSignatures.LinkedIn.PACKAGE_NAME
    override val appName: String = "LinkedIn"
    override val prefKey: String = "block_linkedin"
    override val targetDescription: String =
        "Blocks immersive full-screen vertical video feeds while preserving normal feed posts and messaging."

    private const val MEDIA_VIEWER_PLAYER_ID = "com.linkedin.android:id/media_viewer_video_player"
    private const val HOME_BOTTOM_NAV_ID = "com.linkedin.android:id/home_bottom_nav"

    override fun evaluate(inspector: UiInspector): RuleMatchResult {
        val videoId = inspector.findFirstPresentViewId(TargetAppSignatures.LinkedIn.VIDEO_PLAYER_VIEW_IDS)
        if (videoId == null) {
            return RuleMatchResult(
                isMatch = false,
                packageName = packageName,
                reason = "No LinkedIn immersive video viewer detected"
            )
        }

        val feedId = inspector.findFirstPresentViewId(TargetAppSignatures.LinkedIn.FEED_GUARD_IDS)
        if (feedId != null &&
            videoId == MEDIA_VIEWER_PLAYER_ID &&
            inspector.containsAnyViewId(listOf(HOME_BOTTOM_NAV_ID))
        ) {
            return RuleMatchResult(
                isMatch = false,
                packageName = packageName,
                guardViewId = feedId,
                reason = "Safe: LinkedIn inline feed video preview on home feed, not full-screen video viewer"
            )
        }

        return RuleMatchResult(
            isMatch = true,
            packageName = packageName,
            matchedViewId = videoId,
            reason = "LinkedIn immersive video viewer detected via resource-id: $videoId"
        )
    }
}
