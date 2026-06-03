package com.zorpan.adkiller.ui.main

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.zorpan.adkiller.R
import com.zorpan.adkiller.data.JsonSerializer
import com.zorpan.adkiller.databinding.ActivityMainBinding
import com.zorpan.adkiller.engine.model.AdRule
import com.zorpan.adkiller.ui.capture.NodeCaptureActivity
import com.zorpan.adkiller.ui.editor.RuleEditorActivity
import com.zorpan.adkiller.util.AccessibilityUtil
import com.zorpan.adkiller.util.Constants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private val viewModel: MainViewModel by viewModels()
    private lateinit var adapter: RuleListAdapter

    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri -> handleImport(uri) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupToolbar()
        setupRecyclerView()
        setupButtons()
        observeData()
    }

    override fun onResume() {
        super.onResume()
        updateServiceStatus()
        updateSkipCount()
    }

    private fun setupToolbar() {
        setSupportActionBar(binding.toolbar)
    }

    private fun setupRecyclerView() {
        adapter = RuleListAdapter(
            onToggle = { rule, enabled -> viewModel.toggleRule(rule, enabled) },
            onDelete = { rule -> confirmDelete(rule) },
            onClick = { rule -> openEditor(rule) }
        )
        binding.rvRules.layoutManager = LinearLayoutManager(this)
        binding.rvRules.adapter = adapter
    }

    private fun setupButtons() {
        binding.btnEnableService.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        binding.fabAdd.setOnClickListener {
            openEditor(null)
        }

        binding.btnImport.setOnClickListener {
            importLauncher.launch("application/json")
        }

        binding.btnExport.setOnClickListener {
            exportRules()
        }

        binding.btnCapture.setOnClickListener {
            if (!AccessibilityUtil.isServiceEnabled(this)) {
                Toast.makeText(this, R.string.capture_need_service, Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                return@setOnClickListener
            }
            startActivity(Intent(this, NodeCaptureActivity::class.java))
        }
    }

    private fun observeData() {
        viewModel.allRules.observe(this) { rules ->
            adapter.submitList(rules)
            binding.tvEmpty.visibility = if (rules.isEmpty()) View.VISIBLE else View.GONE
            binding.rvRules.visibility = if (rules.isEmpty()) View.GONE else View.VISIBLE
            val hasWildcard = rules.any { it.enabled && it.packageName == "*" }
            binding.cardWildcardWarn.visibility = if (hasWildcard) View.VISIBLE else View.GONE
        }
    }

    private fun updateServiceStatus() {
        val enabled = AccessibilityUtil.isServiceEnabled(this)
        binding.tvServiceStatus.text = if (enabled) {
            getString(R.string.service_running)
        } else {
            getString(R.string.service_stopped)
        }
        binding.statusIndicator.setBackgroundResource(
            if (enabled) R.drawable.status_dot_active else R.drawable.status_dot
        )
    }

    private fun updateSkipCount() {
        val prefs = getSharedPreferences(Constants.PREFS_NAME, MODE_PRIVATE)
        val today = java.time.LocalDate.now().toString()
        val savedDate = prefs.getString(Constants.KEY_TODAY_DATE, "")
        val count = if (savedDate == today) {
            prefs.getInt(Constants.KEY_TODAY_SKIPPED, 0)
        } else {
            0
        }
        binding.tvSkipCount.text = count.toString()
    }

    private fun confirmDelete(rule: AdRule) {
        AlertDialog.Builder(this)
            .setTitle(R.string.confirm_delete)
            .setMessage(getString(R.string.confirm_delete_msg, rule.name))
            .setPositiveButton(R.string.delete) { _, _ ->
                viewModel.deleteRule(rule)
                Toast.makeText(this, R.string.rule_deleted, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun openEditor(rule: AdRule?) {
        val intent = Intent(this, RuleEditorActivity::class.java)
        rule?.let {
            intent.putExtra(RuleEditorActivity.EXTRA_RULE_ID, it.id)
        }
        startActivity(intent)
    }

    private fun handleImport(uri: Uri?) {
        if (uri == null) return
        try {
            val json = contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
            if (json.isNullOrBlank()) {
                Toast.makeText(this, getString(R.string.import_failed, "文件为空"), Toast.LENGTH_SHORT).show()
                return
            }
            val result = JsonSerializer.importRules(json)
            result.fold(
                onSuccess = { rules ->
                    AlertDialog.Builder(this)
                        .setTitle(R.string.import_confirm)
                        .setMessage(getString(R.string.import_confirm_msg, rules.size))
                        .setPositiveButton("导入") { _, _ ->
                            CoroutineScope(Dispatchers.Main).launch {
                                withContext(Dispatchers.IO) {
                                    viewModel.insertAllRules(rules)
                                }
                                Toast.makeText(
                                    this@MainActivity,
                                    getString(R.string.import_success, rules.size),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                        .setNegativeButton(R.string.cancel, null)
                        .show()
                },
                onFailure = { e ->
                    Toast.makeText(this, getString(R.string.import_failed, e.message ?: ""), Toast.LENGTH_SHORT).show()
                }
            )
        } catch (e: Exception) {
            Toast.makeText(this, getString(R.string.import_failed, e.message ?: ""), Toast.LENGTH_SHORT).show()
        }
    }

    private fun exportRules() {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val rules = viewModel.getAllRulesSync()
                val json = JsonSerializer.exportRules(rules)
                val dir = File(cacheDir, "exports").apply { mkdirs() }
                val file = File(dir, "adkiller_rules_${System.currentTimeMillis()}.json")
                file.writeText(json)

                withContext(Dispatchers.Main) {
                    val uri = androidx.core.content.FileProvider.getUriForFile(
                        this@MainActivity,
                        "${packageName}.fileprovider",
                        file
                    )
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/json"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(Intent.createChooser(shareIntent, getString(R.string.export_rules)))
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@MainActivity, R.string.export_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}
