package com.zorpan.adkiller.engine

import com.zorpan.adkiller.engine.model.AdRule
import com.zorpan.adkiller.util.Constants

class RuleIndex {
    private val index = HashMap<String, List<AdRule>>()
    private var wildcardRules: List<AdRule> = emptyList()

    fun rebuild(rules: List<AdRule>) {
        index.clear()
        val enabled = rules.filter { it.enabled }

        wildcardRules = enabled
            .filter { it.packageName == Constants.WILDCARD_PACKAGE }
            .sortedByDescending { it.priority }

        enabled
            .filter { it.packageName != Constants.WILDCARD_PACKAGE }
            .groupBy { it.packageName }
            .forEach { (pkg, pkgRules) ->
                index[pkg] = pkgRules.sortedByDescending { it.priority }
            }
    }

    fun getRulesForPackage(packageName: String): List<AdRule> {
        val specific = index[packageName]
        return if (specific != null) {
            specific + wildcardRules
        } else if (wildcardRules.isNotEmpty()) {
            wildcardRules
        } else {
            emptyList()
        }
    }

    fun getActivePackageNames(): Set<String> = index.keys.toSet()

    fun hasRulesForPackage(packageName: String): Boolean =
        index.containsKey(packageName) || wildcardRules.isNotEmpty()

    fun isEmpty(): Boolean = index.isEmpty() && wildcardRules.isEmpty()
}
