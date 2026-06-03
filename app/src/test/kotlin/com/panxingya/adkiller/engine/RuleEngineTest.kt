package com.zorpan.adkiller.engine

import com.zorpan.adkiller.engine.model.AdRule
import com.zorpan.adkiller.engine.model.ConditionLogic
import com.zorpan.adkiller.engine.model.MatchCondition
import com.zorpan.adkiller.engine.model.MatchField
import com.zorpan.adkiller.engine.model.MatchOperator
import com.zorpan.adkiller.engine.model.RuleAction
import com.zorpan.adkiller.engine.model.RuleType
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class RuleEngineTest {

    private lateinit var ruleIndex: RuleIndex

    @Before
    fun setup() {
        ruleIndex = RuleIndex()
    }

    @Test
    fun `test rule index rebuild and lookup`() {
        val rules = listOf(
            AdRule(
                name = "Test Rule 1",
                packageName = "com.example.app",
                priority = 100,
                conditions = listOf(MatchCondition(MatchField.TEXT, MatchOperator.CONTAINS, "跳过"))
            ),
            AdRule(
                name = "Test Rule 2",
                packageName = "com.example.app2",
                priority = 50,
                conditions = listOf(MatchCondition(MatchField.TEXT, MatchOperator.CONTAINS, "关闭"))
            ),
            AdRule(
                name = "Wildcard Rule",
                packageName = "*",
                priority = 10,
                conditions = listOf(MatchCondition(MatchField.TEXT, MatchOperator.CONTAINS, "skip"))
            )
        )
        ruleIndex.rebuild(rules)

        // Specific package should get its rules + wildcard
        val app1Rules = ruleIndex.getRulesForPackage("com.example.app")
        assertEquals(2, app1Rules.size)
        assertEquals("Test Rule 1", app1Rules[0].name)
        assertEquals("Wildcard Rule", app1Rules[1].name)

        // Unknown package should get only wildcard
        val unknownRules = ruleIndex.getRulesForPackage("com.unknown.app")
        assertEquals(1, unknownRules.size)
        assertEquals("Wildcard Rule", unknownRules[0].name)

        // Active packages
        val activePackages = ruleIndex.getActivePackageNames()
        assertEquals(2, activePackages.size)
        assertTrue(activePackages.contains("com.example.app"))
        assertTrue(activePackages.contains("com.example.app2"))
    }

    @Test
    fun `test disabled rules are excluded`() {
        val rules = listOf(
            AdRule(
                name = "Enabled Rule",
                enabled = true,
                packageName = "com.example.app",
                conditions = listOf(MatchCondition(MatchField.TEXT, MatchOperator.CONTAINS, "跳过"))
            ),
            AdRule(
                name = "Disabled Rule",
                enabled = false,
                packageName = "com.example.app",
                conditions = listOf(MatchCondition(MatchField.TEXT, MatchOperator.CONTAINS, "关闭"))
            )
        )
        ruleIndex.rebuild(rules)

        val appRules = ruleIndex.getRulesForPackage("com.example.app")
        assertEquals(1, appRules.size)
        assertEquals("Enabled Rule", appRules[0].name)
    }

    @Test
    fun `test priority ordering`() {
        val rules = listOf(
            AdRule(
                name = "Low Priority",
                packageName = "com.example.app",
                priority = 10,
                conditions = listOf(MatchCondition(MatchField.TEXT, MatchOperator.CONTAINS, "低"))
            ),
            AdRule(
                name = "High Priority",
                packageName = "com.example.app",
                priority = 100,
                conditions = listOf(MatchCondition(MatchField.TEXT, MatchOperator.CONTAINS, "高"))
            ),
            AdRule(
                name = "Medium Priority",
                packageName = "com.example.app",
                priority = 50,
                conditions = listOf(MatchCondition(MatchField.TEXT, MatchOperator.CONTAINS, "中"))
            )
        )
        ruleIndex.rebuild(rules)

        val appRules = ruleIndex.getRulesForPackage("com.example.app")
        assertEquals(3, appRules.size)
        assertEquals("High Priority", appRules[0].name)
        assertEquals("Medium Priority", appRules[1].name)
        assertEquals("Low Priority", appRules[2].name)
    }

    @Test
    fun `test empty index`() {
        ruleIndex.rebuild(emptyList())
        assertTrue(ruleIndex.isEmpty())
        assertTrue(ruleIndex.getRulesForPackage("any").isEmpty())
    }

    @Test
    fun `test JSON serializer roundtrip`() {
        val rules = listOf(
            AdRule(
                name = "Test Rule",
                packageName = "com.example.app",
                ruleType = RuleType.SPLASH,
                priority = 100,
                conditions = listOf(
                    MatchCondition(MatchField.TEXT, MatchOperator.CONTAINS, "跳过", true),
                    MatchCondition(MatchField.VIEW_ID, MatchOperator.EQUALS, "skip_btn", false)
                ),
                conditionLogic = ConditionLogic.ANY,
                action = RuleAction.CLICK,
                maxTriggerPerSession = 3,
                cooldownMs = 5000
            )
        )

        val json = com.zorpan.adkiller.data.JsonSerializer.exportRules(rules)
        val imported = com.zorpan.adkiller.data.JsonSerializer.importRules(json)

        assertTrue(imported.isSuccess)
        val importedRules = imported.getOrNull()!!
        assertEquals(1, importedRules.size)
        assertEquals("Test Rule", importedRules[0].name)
        assertEquals("com.example.app", importedRules[0].packageName)
        assertEquals(2, importedRules[0].conditions.size)
        assertEquals(MatchField.TEXT, importedRules[0].conditions[0].field)
        assertEquals(MatchOperator.CONTAINS, importedRules[0].conditions[0].operator)
        assertEquals("跳过", importedRules[0].conditions[0].value)
    }

    @Test
    fun `test JSON import invalid data`() {
        val result = com.zorpan.adkiller.data.JsonSerializer.importRules("invalid json {{{")
        assertTrue(result.isFailure)
    }

    @Test
    fun `test JSON import empty array`() {
        val result = com.zorpan.adkiller.data.JsonSerializer.importRules("{\"schemaVersion\":1,\"exportedAt\":0,\"rules\":[]}")
        assertTrue(result.isSuccess)
        assertEquals(0, result.getOrNull()!!.size)
    }
}
