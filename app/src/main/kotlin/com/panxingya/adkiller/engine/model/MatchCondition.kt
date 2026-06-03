package com.zorpan.adkiller.engine.model

import kotlinx.serialization.Serializable

@Serializable
enum class MatchField {
    TEXT,
    VIEW_ID,
    DESCRIPTION,
    CLASS_NAME
}

@Serializable
enum class MatchOperator {
    EQUALS,
    CONTAINS,
    REGEX,
    STARTS_WITH,
    ENDS_WITH
}

@Serializable
data class MatchCondition(
    val field: MatchField,
    val operator: MatchOperator,
    val value: String,
    val ignoreCase: Boolean = true
)
