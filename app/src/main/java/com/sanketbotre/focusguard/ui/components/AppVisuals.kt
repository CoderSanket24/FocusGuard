package com.sanketbotre.focusguard.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.sanketbotre.focusguard.reconnaissance.TargetAppSignatures
import com.sanketbotre.focusguard.rules.AppRule
import com.sanketbotre.focusguard.ui.theme.BrandInstagram
import com.sanketbotre.focusguard.ui.theme.BrandLinkedIn
import com.sanketbotre.focusguard.ui.theme.BrandYouTube

data class AppBrandVisual(
    val badgeCode: String,
    val accentColor: Color,
    val shortSummary: String
)

object AppBrandVisuals {
    @Composable
    fun forRule(rule: AppRule): AppBrandVisual {
        return when (rule.packageName) {
            TargetAppSignatures.YouTube.PACKAGE_NAME -> AppBrandVisual(
                badgeCode = "YT",
                accentColor = BrandYouTube,
                shortSummary = "Exits full-screen Shorts • Keeps Home & long videos"
            )

            TargetAppSignatures.Instagram.PACKAGE_NAME -> AppBrandVisual(
                badgeCode = "IG",
                accentColor = BrandInstagram,
                shortSummary = "Exits Reels • Keeps Feed, Stories, Search & DMs"
            )

            TargetAppSignatures.LinkedIn.PACKAGE_NAME -> AppBrandVisual(
                badgeCode = "LI",
                accentColor = BrandLinkedIn,
                shortSummary = "Exits vertical video feed • Keeps posts & chat"
            )

            else -> AppBrandVisual(
                badgeCode = rule.appName.take(2).uppercase(),
                accentColor = MaterialTheme.colorScheme.primary,
                shortSummary = rule.targetDescription
            )
        }
    }
}
