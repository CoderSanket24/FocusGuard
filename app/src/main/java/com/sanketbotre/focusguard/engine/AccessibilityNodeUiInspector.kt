package com.sanketbotre.focusguard.engine

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.sanketbotre.focusguard.rules.UiInspector
import kotlin.math.max
import kotlin.math.min

/**
 * Pure JVM helper for validating whether a UI node's screen bounds represent visible on-screen
 * content rather than off-screen recycled ViewPager/RecyclerView siblings or tiny edge-peeks.
 */
object NodeBoundsVisibility {

    fun isVisibleOnScreen(
        isVisibleToUser: Boolean,
        nodeLeft: Int,
        nodeTop: Int,
        nodeRight: Int,
        nodeBottom: Int,
        rootLeft: Int,
        rootTop: Int,
        rootRight: Int,
        rootBottom: Int
    ): Boolean {
        if (!isVisibleToUser) return false
        val intersection = computeIntersection(
            nodeLeft, nodeTop, nodeRight, nodeBottom,
            rootLeft, rootTop, rootRight, rootBottom
        ) ?: return false
        return intersection.first > 0 && intersection.second > 0
    }

    fun isFullScreenOnScreen(
        isVisibleToUser: Boolean,
        nodeLeft: Int,
        nodeTop: Int,
        nodeRight: Int,
        nodeBottom: Int,
        rootLeft: Int,
        rootTop: Int,
        rootRight: Int,
        rootBottom: Int,
        minWidthFraction: Float = FULLSCREEN_MIN_WIDTH_FRACTION,
        minHeightFraction: Float = FULLSCREEN_MIN_HEIGHT_FRACTION
    ): Boolean {
        if (!isVisibleToUser) return false
        val intersection = computeIntersection(
            nodeLeft, nodeTop, nodeRight, nodeBottom,
            rootLeft, rootTop, rootRight, rootBottom
        ) ?: return false

        val rootWidth = rootRight - rootLeft
        val rootHeight = rootBottom - rootTop
        if (rootWidth <= 0 || rootHeight <= 0) {
            return intersection.first > 0 && intersection.second > 0
        }

        val widthFraction = intersection.first.toFloat() / rootWidth.toFloat()
        val heightFraction = intersection.second.toFloat() / rootHeight.toFloat()
        return widthFraction >= minWidthFraction && heightFraction >= minHeightFraction
    }

    private fun computeIntersection(
        nodeLeft: Int,
        nodeTop: Int,
        nodeRight: Int,
        nodeBottom: Int,
        rootLeft: Int,
        rootTop: Int,
        rootRight: Int,
        rootBottom: Int
    ): Pair<Int, Int>? {
        val nodeWidth = nodeRight - nodeLeft
        val nodeHeight = nodeBottom - nodeTop
        if (nodeWidth <= 0 || nodeHeight <= 0) return null

        val rootWidth = rootRight - rootLeft
        val rootHeight = rootBottom - rootTop
        if (rootWidth <= 0 || rootHeight <= 0) {
            return nodeWidth to nodeHeight
        }

        val interWidth = min(nodeRight, rootRight) - max(nodeLeft, rootLeft)
        val interHeight = min(nodeBottom, rootBottom) - max(nodeTop, rootTop)
        if (interWidth <= 0 || interHeight <= 0) return null
        return interWidth to interHeight
    }

    const val FULLSCREEN_MIN_WIDTH_FRACTION = 0.50f
    const val FULLSCREEN_MIN_HEIGHT_FRACTION = 0.35f
}

/**
 * Live Android [UiInspector] backed by an [AccessibilityNodeInfo] root window.
 * Filters out invisible or off-screen cached ViewPager nodes (e.g. Instagram's
 * `swipeable_tab_view_pager` siblings) so only active on-screen UI elements match.
 */
class AccessibilityNodeUiInspector(
    private val rootNode: AccessibilityNodeInfo
) : UiInspector {

    private val rootBounds: Rect by lazy(LazyThreadSafetyMode.NONE) {
        Rect().also { rect ->
            try {
                rootNode.getBoundsInScreen(rect)
            } catch (_: Exception) {
                rect.setEmpty()
            }
        }
    }

    override fun findFirstPresentViewId(viewIds: Collection<String>): String? {
        return findFirstMatchingViewId(viewIds) { node ->
            isNodeVisibleOnScreen(node)
        }
    }

    override fun findFirstFullScreenViewId(viewIds: Collection<String>): String? {
        return findFirstMatchingViewId(viewIds) { node ->
            isNodeFullScreenOnScreen(node)
        }
    }

    override fun findFirstSelectedViewId(viewIds: Collection<String>): String? {
        return findFirstMatchingViewId(viewIds) { node ->
            isNodeVisibleOnScreen(node) && safeIsSelected(node)
        }
    }

    override fun findFirstMatchingContentDescription(descriptions: Collection<String>): String? {
        if (descriptions.isEmpty()) return null
        val descriptionSet = if (descriptions is Set<String>) descriptions else descriptions.toSet()

        val queue = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
        queue.add(rootNode to 0)
        var visited = 0

        while (queue.isNotEmpty() && visited < MAX_NODES_VISITED) {
            val (node, depth) = queue.removeFirst()
            visited++

            val isEditable = try {
                node.isEditable
            } catch (_: Exception) {
                false
            }
            if (!isEditable && isNodeVisibleOnScreen(node)) {
                val desc = try {
                    node.contentDescription?.toString()
                } catch (_: Exception) {
                    null
                }
                if (!desc.isNullOrEmpty() && desc in descriptionSet) {
                    return desc
                }
            }

            if (depth < MAX_DEPTH) {
                val childCount = try {
                    node.childCount
                } catch (_: Exception) {
                    0
                }
                for (i in 0 until childCount) {
                    val child = try {
                        node.getChild(i)
                    } catch (_: Exception) {
                        null
                    }
                    if (child != null) {
                        queue.addLast(child to depth + 1)
                    }
                }
            }
        }
        return null
    }

    private inline fun findFirstMatchingViewId(
        viewIds: Collection<String>,
        predicate: (AccessibilityNodeInfo) -> Boolean
    ): String? {
        for (viewId in viewIds) {
            val matches = try {
                rootNode.findAccessibilityNodeInfosByViewId(viewId)
            } catch (_: Exception) {
                null
            }
            if (matches != null && matches.any(predicate)) {
                return viewId
            }
        }
        return null
    }

    private fun isNodeVisibleOnScreen(node: AccessibilityNodeInfo): Boolean {
        val rect = getVisibleBounds(node) ?: return false
        val rb = rootBounds
        return NodeBoundsVisibility.isVisibleOnScreen(
            isVisibleToUser = true,
            nodeLeft = rect.left,
            nodeTop = rect.top,
            nodeRight = rect.right,
            nodeBottom = rect.bottom,
            rootLeft = rb.left,
            rootTop = rb.top,
            rootRight = rb.right,
            rootBottom = rb.bottom
        )
    }

    private fun isNodeFullScreenOnScreen(node: AccessibilityNodeInfo): Boolean {
        val rect = getVisibleBounds(node) ?: return false
        val rb = rootBounds
        return NodeBoundsVisibility.isFullScreenOnScreen(
            isVisibleToUser = true,
            nodeLeft = rect.left,
            nodeTop = rect.top,
            nodeRight = rect.right,
            nodeBottom = rect.bottom,
            rootLeft = rb.left,
            rootTop = rb.top,
            rootRight = rb.right,
            rootBottom = rb.bottom
        )
    }

    private fun getVisibleBounds(node: AccessibilityNodeInfo): Rect? {
        val visible = try {
            node.isVisibleToUser
        } catch (_: Exception) {
            false
        }
        if (!visible) return null

        val rect = Rect()
        try {
            node.getBoundsInScreen(rect)
        } catch (_: Exception) {
            return null
        }
        return rect
    }

    private fun safeIsSelected(node: AccessibilityNodeInfo): Boolean {
        return try {
            node.isSelected
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        private const val MAX_NODES_VISITED = 300
        private const val MAX_DEPTH = 40
    }
}
