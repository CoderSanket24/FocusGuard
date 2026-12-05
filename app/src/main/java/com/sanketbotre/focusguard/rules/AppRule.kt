package com.sanketbotre.focusguard.rules

/**
 * Abstracts UI tree inspection so rules can execute identically against live Android
 * AccessibilityNodeInfo trees and offline XML UI dump fixtures in unit tests.
 */
interface UiInspector {
    /**
     * Returns the first View ID from [viewIds] present and visibly on screen in the UI hierarchy.
     */
    fun findFirstPresentViewId(viewIds: Collection<String>): String?

    /**
     * Returns the first View ID from [viewIds] occupying a dominant portion of the active window
     * (filtering out off-screen cached ViewPager siblings and tiny horizontal swipe edge-peeks).
     */
    fun findFirstFullScreenViewId(viewIds: Collection<String>): String? =
        findFirstPresentViewId(viewIds)

    /**
     * Returns the first View ID from [viewIds] that is visibly present and marked selected.
     */
    fun findFirstSelectedViewId(viewIds: Collection<String>): String? = null

    /**
     * Returns true if any View ID from [viewIds] is present in the current UI hierarchy.
     */
    fun containsAnyViewId(viewIds: Collection<String>): Boolean =
        findFirstPresentViewId(viewIds) != null

    /**
     * Returns the first matching accessibility content-description from [descriptions], or null.
     */
    fun findFirstMatchingContentDescription(descriptions: Collection<String>): String?
}

/**
 * Result of evaluating an [AppRule] against a UI hierarchy snapshot.
 */
data class RuleMatchResult(
    val isMatch: Boolean,
    val packageName: String,
    val matchedViewId: String? = null,
    val matchedContentDesc: String? = null,
    val guardViewId: String? = null,
    val reason: String
)

/**
 * Contract for per-app short-form video detection rules.
 */
interface AppRule {
    val packageName: String
    val appName: String
    val prefKey: String
    val targetDescription: String

    fun evaluate(inspector: UiInspector): RuleMatchResult
}
