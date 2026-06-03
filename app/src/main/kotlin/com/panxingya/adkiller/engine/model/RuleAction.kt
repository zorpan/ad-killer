package com.zorpan.adkiller.engine.model

import kotlinx.serialization.Serializable

@Serializable
enum class RuleAction {
    CLICK,
    CLICK_PARENT,
    BACK
}
