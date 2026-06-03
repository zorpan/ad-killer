package com.zorpan.adkiller.engine

import android.view.accessibility.AccessibilityNodeInfo
import com.zorpan.adkiller.engine.model.AdRule
import com.zorpan.adkiller.engine.model.ConditionLogic
import com.zorpan.adkiller.engine.model.MatchCondition
import com.zorpan.adkiller.engine.model.MatchField
import com.zorpan.adkiller.engine.model.MatchOperator

object RuleMatcher {

    private const val MAX_TRAVERSAL_DEPTH = 10

    fun findMatchingNode(root: AccessibilityNodeInfo, rule: AdRule): AccessibilityNodeInfo? {
        if (rule.conditions.isEmpty()) return null

        return when (rule.conditionLogic) {
            ConditionLogic.ANY -> findAnyMatch(root, rule.conditions)
            ConditionLogic.ALL -> findAllMatch(root, rule.conditions)
        }
    }

    private fun findAnyMatch(root: AccessibilityNodeInfo, conditions: List<MatchCondition>): AccessibilityNodeInfo? {
        for (condition in conditions) {
            val node = findNodeByCondition(root, condition)
            if (node != null) return node
        }
        return null
    }

    private fun findAllMatch(root: AccessibilityNodeInfo, conditions: List<MatchCondition>): AccessibilityNodeInfo? {
        var matchedNode: AccessibilityNodeInfo? = null
        for (condition in conditions) {
            val node = findNodeByCondition(root, condition) ?: return null
            if (matchedNode == null) matchedNode = node
        }
        return matchedNode
    }

    private fun findNodeByCondition(root: AccessibilityNodeInfo, condition: MatchCondition): AccessibilityNodeInfo? {
        return when (condition.field) {
            MatchField.TEXT -> findByTextMultiStrategy(root, condition)
            MatchField.DESCRIPTION -> findByDescriptionMultiStrategy(root, condition)
            MatchField.VIEW_ID -> findByViewIdMultiStrategy(root, condition)
            MatchField.CLASS_NAME -> findByClassName(root, condition)
        }
    }

    /**
     * Text matching: try findByText API first, then fall back to full tree traversal.
     * This is critical because some apps don't expose text to findByText API.
     */
    private fun findByTextMultiStrategy(root: AccessibilityNodeInfo, condition: MatchCondition): AccessibilityNodeInfo? {
        // Strategy 1: System optimized text search
        val systemResult = findByTextSystem(root, condition)
        if (systemResult != null) return systemResult

        // Strategy 2: Full tree traversal checking text and contentDescription
        return traverseWithLimit(root, MAX_TRAVERSAL_DEPTH) { node ->
            if (!node.isVisibleToUser) return@traverseWithLimit false
            val text = node.text?.toString()
            val desc = node.contentDescription?.toString()
            (text != null && matchesOperator(text, condition)) ||
                    (desc != null && matchesOperator(desc, condition))
        }
    }

    /**
     * Description matching: similar to text but prioritizes contentDescription.
     */
    private fun findByDescriptionMultiStrategy(root: AccessibilityNodeInfo, condition: MatchCondition): AccessibilityNodeInfo? {
        // Strategy 1: System API
        val systemResult = findByTextSystem(root, condition)
        if (systemResult != null) return systemResult

        // Strategy 2: Full traversal checking contentDescription first
        return traverseWithLimit(root, MAX_TRAVERSAL_DEPTH) { node ->
            if (!node.isVisibleToUser) return@traverseWithLimit false
            val desc = node.contentDescription?.toString()
            if (desc != null && matchesOperator(desc, condition)) return@traverseWithLimit true
            val text = node.text?.toString()
            text != null && matchesOperator(text, condition)
        }
    }

    private fun findByTextSystem(root: AccessibilityNodeInfo, condition: MatchCondition): AccessibilityNodeInfo? {
        val nodes = root.findAccessibilityNodeInfosByText(condition.value) ?: return null
        for (node in nodes) {
            if (!node.isVisibleToUser) continue
            if (condition.operator == MatchOperator.CONTAINS && condition.ignoreCase) {
                return node
            }
            val text = node.text?.toString() ?: node.contentDescription?.toString() ?: continue
            if (matchesOperator(text, condition)) {
                return node
            }
        }
        return null
    }

    /**
     * View ID matching: try exact match first, then partial match via tree traversal.
     */
    private fun findByViewIdMultiStrategy(root: AccessibilityNodeInfo, condition: MatchCondition): AccessibilityNodeInfo? {
        // Strategy 1: System API with full ID (e.g., "com.example.app:id/skip_btn")
        val systemResult = root.findAccessibilityNodeInfosByViewId(condition.value)
        if (systemResult != null) {
            for (node in systemResult) {
                if (node.isVisibleToUser) return node
            }
        }

        // Strategy 2: Tree traversal with partial ID matching
        return traverseWithLimit(root, MAX_TRAVERSAL_DEPTH) { node ->
            if (!node.isVisibleToUser) return@traverseWithLimit false
            val viewId = node.viewIdResourceName
            if (viewId != null) {
                when (condition.operator) {
                    MatchOperator.EQUALS -> viewId == condition.value
                    MatchOperator.CONTAINS -> viewId.contains(condition.value, ignoreCase = condition.ignoreCase)
                    MatchOperator.STARTS_WITH -> viewId.startsWith(condition.value, ignoreCase = condition.ignoreCase)
                    MatchOperator.ENDS_WITH -> viewId.endsWith(condition.value, ignoreCase = condition.ignoreCase)
                    MatchOperator.REGEX -> {
                        try {
                            val regex = if (condition.ignoreCase)
                                Regex(condition.value, RegexOption.IGNORE_CASE)
                            else
                                Regex(condition.value)
                            regex.containsMatchIn(viewId)
                        } catch (_: Exception) { false }
                    }
                }
            } else false
        }
    }

    private fun findByClassName(root: AccessibilityNodeInfo, condition: MatchCondition): AccessibilityNodeInfo? {
        return traverseWithLimit(root, MAX_TRAVERSAL_DEPTH) { node ->
            val className = node.className?.toString() ?: return@traverseWithLimit false
            matchesOperator(className, condition)
        }
    }

    private fun matchesOperator(text: String, condition: MatchCondition): Boolean {
        val compareText = if (condition.ignoreCase) text.lowercase() else text
        val compareValue = if (condition.ignoreCase) condition.value.lowercase() else condition.value

        return when (condition.operator) {
            MatchOperator.EQUALS -> compareText == compareValue
            MatchOperator.CONTAINS -> compareText.contains(compareValue)
            MatchOperator.STARTS_WITH -> compareText.startsWith(compareValue)
            MatchOperator.ENDS_WITH -> compareText.endsWith(compareValue)
            MatchOperator.REGEX -> {
                try {
                    val regex = if (condition.ignoreCase) {
                        Regex(condition.value, RegexOption.IGNORE_CASE)
                    } else {
                        Regex(condition.value)
                    }
                    regex.containsMatchIn(text)
                } catch (_: Exception) {
                    false
                }
            }
        }
    }

    private fun traverseWithLimit(
        root: AccessibilityNodeInfo,
        maxDepth: Int,
        predicate: (AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo? {
        if (maxDepth <= 0) return null
        // 注意：不要在此处用 root.isVisibleToUser 做早返 ——
        // 某些应用（如 Bilibili 启动期）窗口根节点为装饰容器，本身 isVisibleToUser=false，
        // 但其子树包含真正可见的"跳过"按钮。predicate 内部已按需校验 visible。
        if (predicate(root)) return root

        for (i in 0 until root.childCount) {
            val child = root.getChild(i) ?: continue
            val result = traverseWithLimit(child, maxDepth - 1, predicate)
            if (result != null) return result
        }
        return null
    }
}
