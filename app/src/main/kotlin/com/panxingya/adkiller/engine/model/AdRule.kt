package com.zorpan.adkiller.engine.model

import kotlinx.serialization.Serializable

@Serializable
enum class RuleType {
    SPLASH,
    POPUP
}

@Serializable
enum class ConditionLogic {
    ANY,
    ALL
}

@Serializable
data class AdRule(
    val id: String = java.util.UUID.randomUUID().toString(),
    val name: String,
    val enabled: Boolean = true,
    val packageName: String = "*",
    val ruleType: RuleType = RuleType.SPLASH,
    val priority: Int = 100,
    val conditions: List<MatchCondition> = emptyList(),
    val conditionLogic: ConditionLogic = ConditionLogic.ANY,
    val action: RuleAction = RuleAction.CLICK,
    val activityFilter: String? = null,
    val maxTriggerPerSession: Int = 3,
    val cooldownMs: Long = 5000,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
