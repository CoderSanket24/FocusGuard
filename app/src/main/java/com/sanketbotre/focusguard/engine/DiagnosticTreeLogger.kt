package com.sanketbotre.focusguard.engine

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Throttled diagnostic tree dumper active only in Dry-Run Mode.
 * Unlike `adb shell uiautomator dump`, this captures live `rootInActiveWindow` nodes directly
 * from AccessibilityService even while full-screen video playback prevents UiAutomator idle state.
 */
class DiagnosticTreeLogger(
    private val minIntervalMs: Long = DEFAULT_INTERVAL_MS,
    private val timeProvider: () -> Long,
    private val logLine: (String) -> Unit
) {
    private var lastDumpTimeMs: Long? = null

    fun shouldLogNow(): Boolean {
        val last = lastDumpTimeMs ?: return true
        val elapsed = timeProvider() - last
        return elapsed < 0L || elapsed >= minIntervalMs
    }

    fun logWindowTree(
        rootNode: AccessibilityNodeInfo?,
        eventPackageName: String,
        eventClassName: String?,
        eventTypeName: String
    ) {
        if (rootNode == null || !shouldLogNow()) return
        lastDumpTimeMs = timeProvider()

        val rootPkg = try {
            rootNode.packageName?.toString()
        } catch (_: Exception) {
            null
        }
        logLine(
            "[DIAG_DUMP] === pkg=$eventPackageName event=$eventTypeName class=${eventClassName.orEmpty()} rootPkg=${rootPkg.orEmpty()} ==="
        )

        val queue = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
        queue.add(rootNode to 0)
        var visited = 0
        var printed = 0
        val bounds = Rect()

        while (queue.isNotEmpty() && visited < MAX_NODES_VISITED && printed < MAX_LINES_PRINTED) {
            val (node, depth) = queue.removeFirst()
            visited++

            val formatted = formatNodeIfInformative(node, depth, bounds)
            if (formatted != null) {
                logLine(formatted)
                printed++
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
        logLine("[DIAG_DUMP] === end (visited=$visited printed=$printed) ===")
    }

    fun reset() {
        lastDumpTimeMs = null
    }

    companion object {
        const val DEFAULT_INTERVAL_MS = 2_000L
        private const val MAX_NODES_VISITED = 250
        private const val MAX_LINES_PRINTED = 80
        private const val MAX_DEPTH = 40

        fun formatSummaryLine(
            depth: Int,
            className: String?,
            viewId: String?,
            contentDesc: String?,
            text: String?,
            isScrollable: Boolean,
            isSelected: Boolean,
            boundsStr: String
        ): String? {
            val hasId = !viewId.isNullOrBlank()
            val hasDesc = !contentDesc.isNullOrBlank()
            val hasText = !text.isNullOrBlank()
            if (!hasId && !hasDesc && !hasText && !isScrollable && !isSelected) {
                return null
            }

            val shortCls = className?.substringAfterLast('.') ?: "View"
            val parts = mutableListOf("d=$depth", "cls=$shortCls")
            if (hasId) parts.add("id=$viewId")
            if (hasDesc) parts.add("desc=\"${contentDesc!!.take(60).replace('\n', ' ')}\"")
            if (hasText) parts.add("text=\"${text!!.take(40).replace('\n', ' ')}\"")
            if (isScrollable) parts.add("scrollable=true")
            if (isSelected) parts.add("selected=true")
            parts.add("bounds=$boundsStr")
            return "[DIAG_DUMP] ${parts.joinToString(" | ")}"
        }

        private fun formatNodeIfInformative(
            node: AccessibilityNodeInfo,
            depth: Int,
            rect: Rect
        ): String? {
            return try {
                node.getBoundsInScreen(rect)
                formatSummaryLine(
                    depth = depth,
                    className = node.className?.toString(),
                    viewId = node.viewIdResourceName,
                    contentDesc = node.contentDescription?.toString(),
                    text = node.text?.toString(),
                    isScrollable = node.isScrollable,
                    isSelected = node.isSelected,
                    boundsStr = "[${rect.left},${rect.top}][${rect.right},${rect.bottom}]"
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}
