package com.zorpan.adkiller.data

import com.zorpan.adkiller.engine.model.AdRule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RuleRepository(private val dao: RuleDao) {

    fun observeAll(): Flow<List<AdRule>> =
        dao.observeAll().map { entities -> entities.map { it.toAdRule() } }

    suspend fun getAll(): List<AdRule> =
        dao.getAll().map { it.toAdRule() }

    suspend fun getEnabled(): List<AdRule> =
        dao.getEnabled().map { it.toAdRule() }

    suspend fun getById(id: String): AdRule? =
        dao.getById(id)?.toAdRule()

    suspend fun getActivePackageNames(): List<String> =
        dao.getActivePackageNames()

    suspend fun insert(rule: AdRule) {
        dao.insert(rule.toEntity())
    }

    suspend fun insertAll(rules: List<AdRule>) {
        dao.insertAll(rules.map { it.toEntity() })
    }

    suspend fun update(rule: AdRule) {
        dao.update(rule.copy(updatedAt = System.currentTimeMillis()).toEntity())
    }

    suspend fun delete(rule: AdRule) {
        dao.delete(rule.toEntity())
    }

    suspend fun deleteById(id: String) {
        dao.deleteById(id)
    }
}
