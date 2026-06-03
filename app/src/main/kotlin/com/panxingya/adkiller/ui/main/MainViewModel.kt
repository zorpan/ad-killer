package com.zorpan.adkiller.ui.main

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.zorpan.adkiller.App
import com.zorpan.adkiller.engine.model.AdRule
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = (application as App).repository

    val allRules: LiveData<List<AdRule>> = repository.observeAll().asLiveData()

    fun deleteRule(rule: AdRule) {
        viewModelScope.launch {
            repository.delete(rule)
        }
    }

    fun toggleRule(rule: AdRule, enabled: Boolean) {
        viewModelScope.launch {
            repository.update(rule.copy(enabled = enabled))
        }
    }

    fun getAllRulesSync(): List<AdRule> {
        var result: List<AdRule> = emptyList()
        val job = viewModelScope.launch {
            result = repository.getAll()
        }
        kotlinx.coroutines.runBlocking { job.join() }
        return result
    }

    suspend fun insertAllRules(rules: List<AdRule>) {
        repository.insertAll(rules)
    }
}
