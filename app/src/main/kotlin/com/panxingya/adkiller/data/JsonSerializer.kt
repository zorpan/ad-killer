package com.zorpan.adkiller.data

import com.zorpan.adkiller.engine.model.AdRule
import com.zorpan.adkiller.engine.model.ConditionLogic
import com.zorpan.adkiller.engine.model.MatchCondition
import com.zorpan.adkiller.engine.model.RuleAction
import com.zorpan.adkiller.engine.model.RuleType
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object JsonSerializer {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Serializable
    data class ExportWrapper(
        val schemaVersion: Int = 1,
        val exportedAt: Long = System.currentTimeMillis(),
        val rules: List<AdRule>
    )

    fun exportRules(rules: List<AdRule>): String {
        return json.encodeToString(ExportWrapper(rules = rules))
    }

    fun importRules(jsonString: String): Result<List<AdRule>> {
        return try {
            val wrapper = json.decodeFromString<ExportWrapper>(jsonString)
            Result.success(wrapper.rules)
        } catch (e: Exception) {
            // Try parsing as plain array for backward compatibility
            try {
                val rules = json.decodeFromString<List<AdRule>>(jsonString)
                Result.success(rules)
            } catch (e2: Exception) {
                Result.failure(e2)
            }
        }
    }
}

fun RuleEntity.toAdRule(): AdRule {
    val conditions = try {
        JsonSerializer.run {
            val j = Json { ignoreUnknownKeys = true }
            j.decodeFromString<List<MatchCondition>>(conditionsJson)
        }
    } catch (_: Exception) {
        emptyList()
    }
    return AdRule(
        id = id,
        name = name,
        enabled = enabled,
        packageName = packageName,
        ruleType = RuleType.valueOf(ruleType),
        priority = priority,
        conditions = conditions,
        conditionLogic = ConditionLogic.valueOf(conditionLogic),
        action = RuleAction.valueOf(action),
        activityFilter = activityFilter,
        maxTriggerPerSession = maxTriggerPerSession,
        cooldownMs = cooldownMs,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}

fun AdRule.toEntity(): RuleEntity {
    val conditionsJson = try {
        val j = Json { encodeDefaults = true }
        j.encodeToString(kotlinx.serialization.builtins.ListSerializer(MatchCondition.serializer()), conditions)
    } catch (_: Exception) {
        "[]"
    }
    return RuleEntity(
        id = id,
        name = name,
        enabled = enabled,
        packageName = packageName,
        ruleType = ruleType.name,
        priority = priority,
        conditionsJson = conditionsJson,
        conditionLogic = conditionLogic.name,
        action = action.name,
        activityFilter = activityFilter,
        maxTriggerPerSession = maxTriggerPerSession,
        cooldownMs = cooldownMs,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}
