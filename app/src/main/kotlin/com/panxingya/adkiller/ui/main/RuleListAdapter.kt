package com.zorpan.adkiller.ui.main

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.zorpan.adkiller.R
import com.zorpan.adkiller.databinding.ItemRuleBinding
import com.zorpan.adkiller.engine.model.AdRule
import com.zorpan.adkiller.engine.model.RuleType

class RuleListAdapter(
    private val onToggle: (AdRule, Boolean) -> Unit,
    private val onDelete: (AdRule) -> Unit,
    private val onClick: (AdRule) -> Unit
) : ListAdapter<AdRule, RuleListAdapter.ViewHolder>(DiffCallback) {

    object DiffCallback : DiffUtil.ItemCallback<AdRule>() {
        override fun areItemsTheSame(old: AdRule, new: AdRule) = old.id == new.id
        override fun areContentsTheSame(old: AdRule, new: AdRule) = old == new
    }

    inner class ViewHolder(private val binding: ItemRuleBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(rule: AdRule) {
            binding.tvRuleName.text = rule.name

            val pkgText = if (rule.packageName == "*") "所有应用" else rule.packageName
            val condText = rule.conditions.joinToString(" / ") { "${it.field.name}: ${it.value}" }
            binding.tvRuleDetail.text = "$pkgText\n$condText"

            binding.chipType.text = when (rule.ruleType) {
                RuleType.SPLASH -> "开屏"
                RuleType.POPUP -> "弹窗"
            }

            binding.switchEnabled.setOnCheckedChangeListener(null)
            binding.switchEnabled.isChecked = rule.enabled
            binding.switchEnabled.setOnCheckedChangeListener { _, checked ->
                onToggle(rule, checked)
            }

            binding.btnDelete.setOnClickListener { onDelete(rule) }
            binding.root.setOnClickListener { onClick(rule) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemRuleBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }
}
