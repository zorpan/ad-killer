package com.zorpan.adkiller.ui.editor

import android.os.Bundle
import android.view.LayoutInflater
import android.widget.ArrayAdapter
import android.widget.Spinner
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.zorpan.adkiller.App
import com.zorpan.adkiller.R
import com.zorpan.adkiller.databinding.ActivityRuleEditorBinding
import com.zorpan.adkiller.databinding.ItemConditionBinding
import com.zorpan.adkiller.engine.model.AdRule
import com.zorpan.adkiller.engine.model.ConditionLogic
import com.zorpan.adkiller.engine.model.MatchCondition
import com.zorpan.adkiller.engine.model.MatchField
import com.zorpan.adkiller.engine.model.MatchOperator
import com.zorpan.adkiller.engine.model.RuleAction
import com.zorpan.adkiller.engine.model.RuleType
import com.zorpan.adkiller.service.capture.CapturedNode
import com.zorpan.adkiller.util.Constants
import com.zorpan.adkiller.util.PackageUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RuleEditorActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_RULE_ID = "rule_id"
        const val EXTRA_CAPTURED_NODE = "captured_node"
    }

    private lateinit var binding: ActivityRuleEditorBinding
    private var editingRuleId: String? = null
    private var installedApps: List<com.zorpan.adkiller.util.AppInfo> = emptyList()

    private val fieldNames = arrayOf("文本内容", "控件ID", "内容描述", "控件类型")
    private val operatorNames = arrayOf("等于", "包含", "正则", "开头是", "结尾是")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRuleEditorBinding.inflate(layoutInflater)
        setContentView(binding.root)

        editingRuleId = intent.getStringExtra(EXTRA_RULE_ID)
        @Suppress("DEPRECATION")
        val capturedNode: CapturedNode? = intent.getParcelableExtra(EXTRA_CAPTURED_NODE)

        setupToolbar()
        setupSpinners()
        setupButtons()
        loadInstalledApps(capturedNode)
        if (capturedNode != null && editingRuleId == null) {
            applyCapturedNode(capturedNode)
        } else {
            loadExistingRule()
        }
    }

    private fun setupToolbar() {
        setSupportActionBar(binding.toolbar)
        binding.toolbar.setNavigationOnClickListener { finish() }
    }

    private fun setupSpinners() {
        // 永远 SPLASH（POPUP 已在 UI 上隐藏）
        binding.toggleRuleType.check(R.id.btn_type_splash)
        binding.toggleLogic.check(R.id.btn_logic_any)
        binding.toggleAction.check(R.id.btn_action_click)
    }

    private fun setupButtons() {
        binding.btnAddCondition.setOnClickListener {
            addConditionRow(null)
        }

        binding.btnSave.setOnClickListener {
            saveRule()
        }

        binding.btnCancel.setOnClickListener {
            finish()
        }
    }

    private fun loadInstalledApps(capturedNode: CapturedNode? = null) {
        lifecycleScope.launch {
            installedApps = withContext(Dispatchers.IO) {
                PackageUtil.getInstalledApps(this@RuleEditorActivity)
            }
            val appNames = listOf(getString(R.string.target_app_all)) +
                    installedApps.map { "${it.appName} (${it.packageName})" }
            val adapter = ArrayAdapter(this@RuleEditorActivity, android.R.layout.simple_dropdown_item_1line, appNames)
            binding.actvTargetApp.setAdapter(adapter)
            if (capturedNode != null) {
                val pkg = capturedNode.packageName
                val app = installedApps.find { it.packageName == pkg }
                binding.actvTargetApp.setText(
                    app?.let { "${it.appName} (${it.packageName})" } ?: pkg,
                    false
                )
            } else if (binding.actvTargetApp.text.isNullOrEmpty()) {
                binding.actvTargetApp.setText(appNames[0], false)
            }
        }
    }

    private fun loadExistingRule() {
        val ruleId = editingRuleId ?: run {
            addConditionRow(null)
            return
        }
        lifecycleScope.launch {
            val rule = withContext(Dispatchers.IO) {
                (application as App).repository.getById(ruleId)
            }
            if (rule != null) {
                binding.toolbar.title = "编辑规则"
                binding.etRuleName.setText(rule.name)

                // Target app
                if (rule.packageName == "*") {
                    binding.actvTargetApp.setText(getString(R.string.target_app_all), false)
                } else {
                    val app = installedApps.find { it.packageName == rule.packageName }
                    binding.actvTargetApp.setText(
                        app?.let { "${it.appName} (${it.packageName})" } ?: rule.packageName,
                        false
                    )
                }

                // Conditions
                binding.containerConditions.removeAllViews()
                for (condition in rule.conditions) {
                    addConditionRow(condition)
                }
                if (rule.conditions.isEmpty()) {
                    addConditionRow(null)
                }

                // Logic
                when (rule.conditionLogic) {
                    ConditionLogic.ANY -> binding.toggleLogic.check(R.id.btn_logic_any)
                    ConditionLogic.ALL -> binding.toggleLogic.check(R.id.btn_logic_all)
                }

                // Action
                when (rule.action) {
                    RuleAction.CLICK -> binding.toggleAction.check(R.id.btn_action_click)
                    RuleAction.CLICK_PARENT -> binding.toggleAction.check(R.id.btn_action_click_parent)
                    RuleAction.BACK -> binding.toggleAction.check(R.id.btn_action_back)
                }

                // Priority
                binding.etPriority.setText(rule.priority.toString())
            } else {
                addConditionRow(null)
            }
        }
    }

    /** 把抓取到的节点回填到表单。优先级：viewId > text > description。 */
    private fun applyCapturedNode(node: CapturedNode) {
        // 规则名
        val shortLabel = node.shortViewId()?.takeIf { it.isNotBlank() }
            ?: node.text?.take(16)
            ?: node.description?.take(16)
            ?: "node"
        binding.etRuleName.setText("捕获-$shortLabel")

        // 默认条件
        binding.containerConditions.removeAllViews()
        when {
            !node.viewId.isNullOrBlank() -> {
                addConditionRow(
                    MatchCondition(
                        MatchField.VIEW_ID,
                        MatchOperator.CONTAINS,
                        node.shortViewId() ?: node.viewId
                    )
                )
            }
            !node.text.isNullOrBlank() -> {
                addConditionRow(
                    MatchCondition(MatchField.TEXT, MatchOperator.CONTAINS, node.text.trim())
                )
            }
            !node.description.isNullOrBlank() -> {
                addConditionRow(
                    MatchCondition(MatchField.DESCRIPTION, MatchOperator.CONTAINS, node.description.trim())
                )
            }
            else -> addConditionRow(null)
        }

        // 动作：若节点本身不可点击，自动选 CLICK_PARENT
        if (!node.clickable) {
            binding.toggleAction.check(R.id.btn_action_click_parent)
        }
        binding.etPriority.setText(Constants.DEFAULT_PRIORITY.toString())
    }

    private fun addConditionRow(condition: MatchCondition?) {
        val conditionBinding = ItemConditionBinding.inflate(
            LayoutInflater.from(this),
            binding.containerConditions,
            false
        )

        // Field spinner
        val fieldAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, fieldNames)
        fieldAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        conditionBinding.spinnerField.adapter = fieldAdapter
        condition?.let {
            conditionBinding.spinnerField.setSelection(it.field.ordinal)
        }

        // Operator spinner
        val opAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, operatorNames)
        opAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        conditionBinding.spinnerOperator.adapter = opAdapter
        condition?.let {
            conditionBinding.spinnerOperator.setSelection(it.operator.ordinal)
        }

        // Value
        condition?.let {
            conditionBinding.etConditionValue.setText(it.value)
        }

        // Remove
        conditionBinding.btnRemoveCondition.setOnClickListener {
            binding.containerConditions.removeView(conditionBinding.root)
        }

        binding.containerConditions.addView(conditionBinding.root)
    }

    private fun collectConditions(): List<MatchCondition> {
        val conditions = mutableListOf<MatchCondition>()
        for (i in 0 until binding.containerConditions.childCount) {
            val view = binding.containerConditions.getChildAt(i)
            val fieldSpinner = view.findViewById<Spinner>(R.id.spinner_field)
            val opSpinner = view.findViewById<Spinner>(R.id.spinner_operator)
            val valueEdit = view.findViewById<com.google.android.material.textfield.TextInputEditText>(
                R.id.et_condition_value
            )

            val fieldIdx = fieldSpinner?.selectedItemPosition ?: 0
            val opIdx = opSpinner?.selectedItemPosition ?: 0
            val value = valueEdit?.text?.toString() ?: ""

            if (value.isNotBlank()) {
                conditions.add(
                    MatchCondition(
                        field = MatchField.entries[fieldIdx],
                        operator = MatchOperator.entries[opIdx],
                        value = value.trim(),
                        ignoreCase = true
                    )
                )
            }
        }
        return conditions
    }

    private fun getSelectedPackage(): String {
        val text = binding.actvTargetApp.text.toString()
        if (text == getString(R.string.target_app_all)) return "*"

        // Try to extract package name from "AppName (package.name)" format
        val match = Regex("\\((.+)\\)$").find(text)
        return match?.groupValues?.get(1) ?: text
    }

    private fun saveRule() {
        val name = binding.etRuleName.text.toString().trim()
        if (name.isBlank()) {
            Toast.makeText(this, R.string.error_invalid_rule, Toast.LENGTH_SHORT).show()
            return
        }

        val conditions = collectConditions()
        if (conditions.isEmpty()) {
            Toast.makeText(this, R.string.error_invalid_rule, Toast.LENGTH_SHORT).show()
            return
        }

        val logic = when (binding.toggleLogic.checkedButtonId) {
            R.id.btn_logic_all -> ConditionLogic.ALL
            else -> ConditionLogic.ANY
        }

        val action = when (binding.toggleAction.checkedButtonId) {
            R.id.btn_action_click_parent -> RuleAction.CLICK_PARENT
            R.id.btn_action_back -> RuleAction.BACK
            else -> RuleAction.CLICK
        }

        val priority = binding.etPriority.text.toString().toIntOrNull() ?: Constants.DEFAULT_PRIORITY

        val rule = AdRule(
            id = editingRuleId ?: java.util.UUID.randomUUID().toString(),
            name = name,
            packageName = getSelectedPackage(),
            ruleType = RuleType.SPLASH,
            priority = priority,
            conditions = conditions,
            conditionLogic = logic,
            action = action
        )

        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                val repo = (application as App).repository
                if (editingRuleId != null) {
                    repo.update(rule)
                } else {
                    repo.insert(rule)
                }
            }
            Toast.makeText(this@RuleEditorActivity, R.string.rule_saved, Toast.LENGTH_SHORT).show()
            finish()
        }
    }
}
