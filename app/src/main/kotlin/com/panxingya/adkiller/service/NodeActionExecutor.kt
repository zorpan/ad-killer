package com.zorpan.adkiller.service

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import com.zorpan.adkiller.engine.model.RuleAction

object NodeActionExecutor {
    private const val TAG = "NodeActionExecutor"

    fun execute(
        service: AccessibilityService,
        node: AccessibilityNodeInfo,
        action: RuleAction
    ): Boolean {
        return try {
            when (action) {
                RuleAction.CLICK -> performClick(node)
                RuleAction.CLICK_PARENT -> performClickParent(node)
                RuleAction.BACK -> performBack(service)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Action execution failed: ${e.message}")
            false
        }
    }

    private fun performClick(node: AccessibilityNodeInfo): Boolean {
        // Try 1: Direct click on the node
        if (node.isClickable) {
            Log.d(TAG, "Clicking node directly: ${node.className}")
            return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }

        // Try 2: Walk up the tree to find a clickable ancestor
        var current: AccessibilityNodeInfo? = node.parent
        var depth = 0
        while (current != null && depth < 5) {
            if (current.isClickable) {
                Log.d(TAG, "Clicking ancestor at depth $depth: ${current.className}")
                return current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            current = current.parent
            depth++
        }

        // Try 3: Force click even if not marked clickable (some custom views)
        Log.d(TAG, "Force clicking non-clickable node: ${node.className}")
        if (node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true

        // Try 4: Use gesture-based click via accessibility action
        try {
            val args = Bundle()
            if (node.performAction(AccessibilityNodeInfo.ACTION_CLICK, args)) return true
        } catch (_: Exception) { }

        return false
    }

    private fun performClickParent(node: AccessibilityNodeInfo): Boolean {
        val parent = node.parent
        if (parent != null) {
            if (parent.isClickable) {
                return parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            return performClick(parent)
        }
        return performClick(node)
    }

    private fun performBack(service: AccessibilityService): Boolean {
        return service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
    }
}
