package com.sanketbotre.focusguard.reconnaissance

import com.sanketbotre.focusguard.engine.NodeBoundsVisibility
import com.sanketbotre.focusguard.rules.RuleMatchResult
import com.sanketbotre.focusguard.rules.RuleRegistry
import com.sanketbotre.focusguard.rules.UiInspector
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory

data class DumpBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
)

data class DumpNode(
    val resourceId: String,
    val contentDesc: String,
    val className: String,
    val packageName: String,
    val text: String,
    val bounds: DumpBounds? = null,
    val selected: Boolean = false,
    val visibleToUser: Boolean = true
)

data class AnalysisResult(
    val isTargetPlayer: Boolean,
    val matchedPackage: String? = null,
    val matchedPlayerId: String? = null,
    val detectedShelfGuardId: String? = null,
    val reason: String
)

/**
 * [UiInspector] backed by parsed XML dump nodes for offline reconnaissance and unit testing.
 * Mirrors live [com.sanketbotre.focusguard.engine.AccessibilityNodeUiInspector] visibility,
 * bounds-clipping, and selection semantics whenever dump attributes are present.
 */
class DumpNodeUiInspector(nodes: List<DumpNode>) : UiInspector {

    private val nodesWithIds: List<DumpNode> = nodes.filter { it.resourceId.isNotBlank() }

    private val rootBounds: DumpBounds? = nodes
        .firstOrNull { it.bounds != null && (it.bounds.right - it.bounds.left) > 0 && (it.bounds.bottom - it.bounds.top) > 0 }
        ?.bounds

    private val visibleContentDescs: Set<String> = nodes
        .asSequence()
        .filter { it.contentDesc.isNotBlank() && isNodeVisible(it) }
        .map { it.contentDesc }
        .toSet()

    override fun findFirstPresentViewId(viewIds: Collection<String>): String? {
        return nodesWithIds
            .firstOrNull { it.resourceId in viewIds && isNodeVisible(it) }
            ?.resourceId
    }

    override fun findFirstFullScreenViewId(viewIds: Collection<String>): String? {
        return nodesWithIds
            .firstOrNull { it.resourceId in viewIds && isNodeFullScreen(it) }
            ?.resourceId
    }

    override fun findFirstSelectedViewId(viewIds: Collection<String>): String? {
        return nodesWithIds
            .firstOrNull { it.resourceId in viewIds && it.selected && isNodeVisible(it) }
            ?.resourceId
    }

    override fun findFirstMatchingContentDescription(descriptions: Collection<String>): String? {
        return visibleContentDescs.firstOrNull { it in descriptions }
    }

    private inline fun matchesNodeBounds(
        node: DumpNode,
        predicate: (DumpBounds, DumpBounds?) -> Boolean
    ): Boolean {
        if (!node.visibleToUser) return false
        val b = node.bounds ?: return true
        return predicate(b, rootBounds)
    }

    private fun isNodeVisible(node: DumpNode): Boolean = matchesNodeBounds(node) { b, rb ->
        if (rb == null) {
            (b.right - b.left) > 0 && (b.bottom - b.top) > 0
        } else {
            NodeBoundsVisibility.isVisibleOnScreen(
                isVisibleToUser = true,
                nodeLeft = b.left,
                nodeTop = b.top,
                nodeRight = b.right,
                nodeBottom = b.bottom,
                rootLeft = rb.left,
                rootTop = rb.top,
                rootRight = rb.right,
                rootBottom = rb.bottom
            )
        }
    }

    private fun isNodeFullScreen(node: DumpNode): Boolean = matchesNodeBounds(node) { b, rb ->
        if (rb == null) {
            (b.right - b.left) > 0 && (b.bottom - b.top) > 0
        } else {
            NodeBoundsVisibility.isFullScreenOnScreen(
                isVisibleToUser = true,
                nodeLeft = b.left,
                nodeTop = b.top,
                nodeRight = b.right,
                nodeBottom = b.bottom,
                rootLeft = rb.left,
                rootTop = rb.top,
                rootRight = rb.right,
                rootBottom = rb.bottom
            )
        }
    }
}

object UiHierarchyAnalyzer {

    private val BOUNDS_REGEX = Regex("""\[(-?\d+),(-?\d+)]\[(-?\d+),(-?\d+)]""")

    internal fun parseBounds(raw: String?): DumpBounds? {
        if (raw.isNullOrBlank()) return null
        val match = BOUNDS_REGEX.matchEntire(raw.trim()) ?: return null
        val (l, t, r, b) = match.destructured
        return DumpBounds(l.toInt(), t.toInt(), r.toInt(), b.toInt())
    }

    /**
     * Parses a UI Automator XML dump string into a flat list of DumpNode elements.
     */
    fun parseDumpXml(xmlContent: String): List<DumpNode> {
        if (xmlContent.isBlank()) return emptyList()

        val factory = DocumentBuilderFactory.newInstance()
        val builder = factory.newDocumentBuilder()
        val doc = builder.parse(InputSource(StringReader(xmlContent)))
        val nodeList = doc.getElementsByTagName("node")

        val result = mutableListOf<DumpNode>()
        for (i in 0 until nodeList.length) {
            val item = nodeList.item(i)
            if (item.nodeType == Node.ELEMENT_NODE) {
                val element = item as Element
                val visibleAttr = element.getAttribute("visible-to-user")
                result.add(
                    DumpNode(
                        resourceId = element.getAttribute("resource-id").orEmpty(),
                        contentDesc = element.getAttribute("content-desc").orEmpty(),
                        className = element.getAttribute("class").orEmpty(),
                        packageName = element.getAttribute("package").orEmpty(),
                        text = element.getAttribute("text").orEmpty(),
                        bounds = parseBounds(element.getAttribute("bounds")),
                        selected = element.getAttribute("selected").equals("true", ignoreCase = true),
                        visibleToUser = visibleAttr.isBlank() || visibleAttr.equals("true", ignoreCase = true)
                    )
                )
            }
        }
        return result
    }

    /**
     * Analyzes extracted nodes against [RuleRegistry] rules (YouTube and LinkedIn).
     * Strictly differentiates vertical players from feed shelves.
     */
    fun analyze(nodes: List<DumpNode>): AnalysisResult {
        if (nodes.isEmpty()) {
            return AnalysisResult(
                isTargetPlayer = false,
                reason = "Empty UI hierarchy"
            )
        }

        val inspector = DumpNodeUiInspector(nodes)
        val packagesInDump = nodes.asSequence()
            .map { it.packageName }
            .filter { it.isNotBlank() }
            .toSet()

        val candidateRules = if (packagesInDump.isNotEmpty()) {
            packagesInDump.mapNotNull { RuleRegistry.getRuleForPackage(it) }
        } else {
            RuleRegistry.allRules
        }

        var guardResult: RuleMatchResult? = null
        for (rule in candidateRules) {
            val result = rule.evaluate(inspector)
            if (result.isMatch) {
                return result.toAnalysisResult()
            }
            if (result.guardViewId != null && guardResult == null) {
                guardResult = result
            }
        }

        if (guardResult != null) {
            return guardResult.toAnalysisResult()
        }

        return AnalysisResult(
            isTargetPlayer = false,
            reason = "No target short-form video players matched"
        )
    }

    private fun RuleMatchResult.toAnalysisResult(): AnalysisResult {
        return AnalysisResult(
            isTargetPlayer = isMatch,
            matchedPackage = packageName,
            matchedPlayerId = matchedViewId,
            detectedShelfGuardId = guardViewId,
            reason = reason
        )
    }
}
