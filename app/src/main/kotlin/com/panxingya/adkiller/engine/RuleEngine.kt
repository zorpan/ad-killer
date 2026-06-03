package com.zorpan.adkiller.engine

import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import com.zorpan.adkiller.engine.model.AdRule
import com.zorpan.adkiller.engine.model.RuleType

data class MatchResult(
    val rule: AdRule,
    val matchedNode: AccessibilityNodeInfo
)

class RuleEngine {
    private val ruleIndex = RuleIndex()
    private val triggerCount = HashMap<String, Int>()
    private val lastTriggerTime = HashMap<String, Long>()

    fun updateRules(rules: List<AdRule>) {
        ruleIndex.rebuild(rules)
        triggerCount.clear()
        lastTriggerTime.clear()
    }

    fun getActivePackageNames(): Set<String> = ruleIndex.getActivePackageNames()

    fun hasRulesForPackage(packageName: String): Boolean =
        ruleIndex.hasRulesForPackage(packageName)

    fun findMatch(packageName: String, root: AccessibilityNodeInfo, currentActivity: String?): MatchResult? {
        val rules = ruleIndex.getRulesForPackage(packageName)
        if (rules.isEmpty()) return null

        for (rule in rules) {
            // 仅执行开屏类型规则；POPUP / 其它类型即使存在也跳过（保留数据兼容性）
            if (rule.ruleType != RuleType.SPLASH) {
                Log.v("RuleEngine", "skip non-SPLASH rule: ${rule.name}")
                continue
            }

            // Check activity filter
            if (rule.activityFilter != null && currentActivity != null) {
                if (!currentActivity.contains(rule.activityFilter, ignoreCase = true)) {
                    continue
                }
            }

            // Check cooldown (per rule)
            val lastTime = lastTriggerTime[rule.id] ?: 0
            if (System.currentTimeMillis() - lastTime < rule.cooldownMs) {
                continue
            }

            // Check trigger limit
            val count = triggerCount[rule.id] ?: 0
            if (count >= rule.maxTriggerPerSession) {
                continue
            }

            // Try matching
            val matchedNode = RuleMatcher.findMatchingNode(root, rule)
            if (matchedNode != null) {
                triggerCount[rule.id] = count + 1
                lastTriggerTime[rule.id] = System.currentTimeMillis()
                return MatchResult(rule, matchedNode)
            }
        }
        return null
    }

    /**
     * Reset only trigger counts for a package (on activity change).
     * Keeps lastTriggerTime so cooldown is preserved.
     */
    fun resetTriggerCount(packageName: String) {
        val rules = ruleIndex.getRulesForPackage(packageName)
        for (rule in rules) {
            triggerCount[rule.id] = 0
        }
    }

    fun resetSession() {
        triggerCount.clear()
    }

    fun resetSessionForPackage(packageName: String) {
        val rules = ruleIndex.getRulesForPackage(packageName)
        for (rule in rules) {
            triggerCount.remove(rule.id)
            // Don't clear lastTriggerTime - keep cooldown intact
        }
    }
}
