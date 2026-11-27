package com.sanketbotre.focusguard.engine

import android.view.accessibility.AccessibilityNodeInfo
import com.sanketbotre.focusguard.rules.UiInspector

/**
 * Live Android [UiInspector] backed by an [AccessibilityNodeInfo] root window.
 * Uses fast native ID lookup for View IDs and bounded BFS for fallback content-description checks.
 */
class AccessibilityNodeUiInspector(
    private val rootNode: AccessibilityNodeInfo
) : UiInspector {

    override fun findFirstPresentViewId(viewIds: Collection<String>): String? {
        for (viewId in viewIds) {
            val matches = try {
                rootNode.findAccessibilityNodeInfosByViewId(viewId)
            } catch (_: Exception) {
                null
            }
            if (!matches.isNullOrEmpty()) {
                return viewId
            }
        }
        return null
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
            if (!isEditable) {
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

    companion object {
        private const val MAX_NODES_VISITED = 150
        private const val MAX_DEPTH = 15
    }
}
