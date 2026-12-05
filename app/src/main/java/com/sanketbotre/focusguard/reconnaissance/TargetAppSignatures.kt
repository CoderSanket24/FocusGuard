package com.sanketbotre.focusguard.reconnaissance

/**
 * Verified view IDs, exclusion guards, and heuristic signatures for target apps
 * obtained through ADB UI Automator reconnaissance.
 */
object TargetAppSignatures {

    object YouTube {
        const val PACKAGE_NAME = "com.google.android.youtube"

        /**
         * Resource IDs found strictly in the full-screen vertical Shorts player.
         */
        val PLAYER_VIEW_IDS = setOf(
            "com.google.android.youtube:id/reel_player_page_container",
            "com.google.android.youtube:id/shorts_player",
            "com.google.android.youtube:id/reel_recycler",
            "com.google.android.youtube:id/reel_watch_fragment_root",
            "com.google.android.youtube:id/reel_container"
        )

        /**
         * Resource IDs representing horizontal "Shorts" shelves on the home or search feeds.
         * Critical Guard: Detection must NEVER trigger BACK when these are present without the player.
         */
        val SHELF_GUARD_IDS = setOf(
            "com.google.android.youtube:id/rich_shelf_header_layout",
            "com.google.android.youtube:id/shorts_shelf",
            "com.google.android.youtube:id/shelf_header"
        )

        /**
         * Fallback heuristic content-descriptions unique to the vertical Shorts player.
         */
        val PLAYER_CONTENT_DESCRIPTIONS = setOf(
            "Shorts player",
            "Sound used in this Short",
            "Remix this video",
            "Reel player"
        )
    }

    object LinkedIn {
        const val PACKAGE_NAME = "com.linkedin.android"

        /**
         * Resource IDs found in LinkedIn's immersive full-screen vertical video feed.
         * Includes live-verified ViewPager & overlay IDs from com.linkedin.android.
         */
        val VIDEO_PLAYER_VIEW_IDS = setOf(
            "com.linkedin.android:id/media_viewer_vertical_view_pager",
            "com.linkedin.android:id/media_viewer_social_actions",
            "com.linkedin.android:id/immersive_video_container",
            "com.linkedin.android:id/video_feed_recycler",
            "com.linkedin.android:id/full_screen_video_player",
            "com.linkedin.android:id/media_viewer_video_player"
        )

        /**
         * Standard feed post container IDs (must not be treated as standalone immersive video
         * when an inline preview shares the main feed screen).
         */
        val FEED_GUARD_IDS = setOf(
            "com.linkedin.android:id/sdui_compose_view",
            "sdui:lazyColumn",
            "com.linkedin.android:id/feed_item_v2",
            "com.linkedin.android:id/home_bottom_nav",
            "com.linkedin.android:id/feed_recycler_view"
        )

        val INLINE_NAV_BAR_IDS = setOf(
            "com.linkedin.android:id/home_bottom_nav",
            "com.linkedin.android:id/home_bottom_bar"
        )
    }

    object Instagram {
        const val PACKAGE_NAME = "com.instagram.android"

        /**
         * Resource IDs belonging to Instagram's Reels (Clips) vertical feed viewer.
         * Note: Instagram uses "reel_viewer_*" internally for Stories, whereas Reels use "clips_*".
         */
        val REELS_PLAYER_VIEW_IDS = setOf(
            "com.instagram.android:id/clips_viewer_view_pager",
            "com.instagram.android:id/clips_viewer_fragment_container",
            "com.instagram.android:id/clips_viewer_container",
            "com.instagram.android:id/root_clips_layout",
            "com.instagram.android:id/clips_swipe_refresh_container",
            "com.instagram.android:id/clips_video_container",
            "com.instagram.android:id/clips_media_component"
        )

        /**
         * Guards protecting Instagram Stories, Direct Messages, Explore Grid, and Home Feed posts.
         */
        val FEED_GUARD_IDS = setOf(
            "com.instagram.android:id/reel_viewer_root",
            "com.instagram.android:id/stories_tray",
            "com.instagram.android:id/reels_tray_container",
            "com.instagram.android:id/direct_inbox_container",
            "com.instagram.android:id/main_feed_action_bar",
            "com.instagram.android:id/title_logo",
            "com.instagram.android:id/row_feed_profile_header",
            "com.instagram.android:id/row_feed_photo_profile_imageview",
            "com.instagram.android:id/row_feed_photo_imageview",
            "com.instagram.android:id/explore_action_bar"
        )

        /**
         * Bottom navigation tabs in `swipeable_tab_view_pager` other than Reels (`clips_tab`).
         * When any of these tabs is actively selected, cached Reels siblings must never trigger Back.
         */
        val NON_REELS_TAB_IDS = setOf(
            "com.instagram.android:id/feed_tab",
            "com.instagram.android:id/direct_tab",
            "com.instagram.android:id/search_tab",
            "com.instagram.android:id/profile_tab"
        )

        val FULLSCREEN_REELS_VIEWER_IDS = setOf(
            "com.instagram.android:id/clips_viewer_view_pager",
            "com.instagram.android:id/clips_viewer_fragment_container",
            "com.instagram.android:id/clips_viewer_container",
            "com.instagram.android:id/root_clips_layout",
            "com.instagram.android:id/clips_swipe_refresh_container"
        )
    }
}
