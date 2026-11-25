package com.sanketbotre.focusguard.reconnaissance

import com.sanketbotre.focusguard.rules.RuleMatchResult
import com.sanketbotre.focusguard.rules.RuleRegistry
import com.sanketbotre.focusguard.rules.UiInspector
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory

data class DumpNode(
    val resourceId: String,
    val contentDesc: String,
    val className: String,
    val packageName: String,
    val text: String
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
 */
class DumpNodeUiInspector(nodes: List<DumpNode>) : UiInspector {

    private val resourceIdSet: Set<String> = nodes
        .asSequence()
        .map { it.resourceId }
        .filter { it.isNotBlank() }
        .toSet()

    private val contentDescSet: Set<String> = nodes
        .asSequence()
        .map { it.contentDesc }
        .filter { it.isNotBlank() }
        .toSet()

    override fun findFirstPresentViewId(viewIds: Collection<String>): String? {
        return resourceIdSet.firstOrNull { it in viewIds }
    }

    override fun findFirstMatchingContentDescription(descriptions: Collection<String>): String? {
        return contentDescSet.firstOrNull { it in descriptions }
    }
}

object UiHierarchyAnalyzer {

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
                result.add(
                    DumpNode(
                        resourceId = element.getAttribute("resource-id").orEmpty(),
                        contentDesc = element.getAttribute("content-desc").orEmpty(),
                        className = element.getAttribute("class").orEmpty(),
                        packageName = element.getAttribute("package").orEmpty(),
                        text = element.getAttribute("text").orEmpty()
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
