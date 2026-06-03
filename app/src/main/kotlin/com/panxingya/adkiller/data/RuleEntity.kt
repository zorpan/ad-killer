package com.zorpan.adkiller.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "rules", indices = [Index("package_name")])
data class RuleEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val enabled: Boolean,
    @ColumnInfo(name = "package_name")
    val packageName: String,
    @ColumnInfo(name = "rule_type")
    val ruleType: String,
    val priority: Int,
    @ColumnInfo(name = "conditions_json")
    val conditionsJson: String,
    @ColumnInfo(name = "condition_logic")
    val conditionLogic: String,
    val action: String,
    @ColumnInfo(name = "activity_filter")
    val activityFilter: String?,
    @ColumnInfo(name = "max_trigger_per_session")
    val maxTriggerPerSession: Int,
    @ColumnInfo(name = "cooldown_ms")
    val cooldownMs: Long,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
)
