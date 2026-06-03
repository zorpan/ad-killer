package com.zorpan.adkiller

import android.app.Application
import com.zorpan.adkiller.data.RuleDatabase
import com.zorpan.adkiller.data.RuleRepository
import com.zorpan.adkiller.engine.model.AdRule
import com.zorpan.adkiller.engine.model.MatchCondition
import com.zorpan.adkiller.engine.model.MatchField
import com.zorpan.adkiller.engine.model.MatchOperator
import com.zorpan.adkiller.engine.model.RuleAction
import com.zorpan.adkiller.engine.model.RuleType
import com.zorpan.adkiller.service.capture.NodeCaptureBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class App : Application() {
    val database by lazy { RuleDatabase.getInstance(this) }
    val repository by lazy { RuleRepository(database.ruleDao()) }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    companion object {
        // 升到 3 表示移除老版本的弹窗预置规则，并使用精简的 6 条 SPLASH 集合
        private const val DEFAULT_RULES_VERSION = 3
        private const val PREFS_KEY_RULES_VERSION = "default_rules_version"

        /** 被旧版本预置的弹窗规则名（迁移时清理）。 */
        private val LEGACY_POPUP_RULE_NAMES = setOf(
            "通用-弹窗关闭(知道了)",
            "通用-弹窗关闭(关闭)",
            "通用-弹窗关闭(我知道了)"
        )

        /** 被旧版本预置的 SPLASH 规则名（迁移时清理后重建）。 */
        private val LEGACY_SPLASH_RULE_NAMES = setOf(
            "通用-跳过广告",
            "通用-跳过广告(ID)",
            "通用-跳过广告(ID:close)",
            "通用-点击跳过",
            "通用-关闭广告",
            "通用-倒计时跳过",
            "通用-跳过(n秒)",
            "通用-skip文本"
        )
    }

    override fun onCreate() {
        super.onCreate()
        NodeCaptureBridge.init(this)
        appScope.launch {
            initDefaultRules()
        }
    }

    private suspend fun initDefaultRules() {
        val prefs = getSharedPreferences("adkiller_prefs", MODE_PRIVATE)
        val savedVersion = prefs.getInt(PREFS_KEY_RULES_VERSION, 0)

        if (savedVersion >= DEFAULT_RULES_VERSION) return

        if (savedVersion in 1..2) {
            // 仅删除老版本预置的（通配 + 已知名字）规则；用户自建规则保留
            val existing = repository.getAll()
            val toDelete = existing.filter {
                it.packageName == "*" &&
                        (it.name in LEGACY_POPUP_RULE_NAMES || it.name in LEGACY_SPLASH_RULE_NAMES)
            }
            toDelete.forEach { repository.delete(it) }
        }

        repository.insertAll(buildDefaultRules())
        prefs.edit().putInt(PREFS_KEY_RULES_VERSION, DEFAULT_RULES_VERSION).apply()
    }

    /** 6 条精简通用 SPLASH 默认规则。 */
    private fun buildDefaultRules(): List<AdRule> {
        fun splash(name: String, priority: Int, field: MatchField, op: MatchOperator, value: String) = AdRule(
            name = name,
            packageName = "*",
            ruleType = RuleType.SPLASH,
            priority = priority,
            conditions = listOf(MatchCondition(field, op, value)),
            action = RuleAction.CLICK,
            maxTriggerPerSession = 2,
            cooldownMs = 3000
        )
        return listOf(
            splash("通用-跳过", 60, MatchField.TEXT, MatchOperator.CONTAINS, "跳过"),
            splash("通用-跳过广告", 55, MatchField.TEXT, MatchOperator.CONTAINS, "跳过广告"),
            splash("通用-倒计时跳过", 50, MatchField.TEXT, MatchOperator.REGEX, "\\d+\\s*跳过|跳过\\s*\\d+"),
            splash("通用-skip文本", 45, MatchField.TEXT, MatchOperator.CONTAINS, "skip"),
            splash("通用-skip ID", 50, MatchField.VIEW_ID, MatchOperator.CONTAINS, "skip"),
            splash("通用-close ID", 40, MatchField.VIEW_ID, MatchOperator.CONTAINS, "close")
        )
    }
}
