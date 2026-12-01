package com.sanketbotre.focusguard.rules

/**
 * Central registry mapping monitored target app package names to their [AppRule].
 */
object RuleRegistry {

    val allRules: List<AppRule> = listOf(
        YouTubeShortsRule,
        InstagramReelsRule,
        LinkedInVideoRule
    )

    private val rulesByPackage: Map<String, AppRule> = allRules.associateBy { it.packageName }

    fun getRuleForPackage(packageName: String): AppRule? = rulesByPackage[packageName]

    fun getSupportedPackages(): Set<String> = rulesByPackage.keys
}
