package com.zorpan.adkiller.ui.capture

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.zorpan.adkiller.databinding.ActivityNodeCaptureBinding
import com.zorpan.adkiller.service.capture.CapturedNode
import com.zorpan.adkiller.service.capture.NodeCaptureBridge
import com.zorpan.adkiller.ui.editor.RuleEditorActivity
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * 节点抓取界面：
 *  - IDLE：显示按钮让用户开始抓取（armCapture），并退到后台；
 *  - ARMED：等待抓取完成；
 *  - READY：展示节点列表，点击节点跳到 RuleEditor 自动回填条件。
 */
class NodeCaptureActivity : AppCompatActivity() {

    private lateinit var binding: ActivityNodeCaptureBinding
    private lateinit var adapter: CapturedNodeAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityNodeCaptureBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)
        binding.toolbar.setNavigationOnClickListener { finish() }

        adapter = CapturedNodeAdapter { node -> onPickNode(node) }
        binding.rvNodes.layoutManager = LinearLayoutManager(this)
        binding.rvNodes.adapter = adapter

        binding.btnArm.setOnClickListener {
            NodeCaptureBridge.armCapture()
            Toast.makeText(this, "4 秒后将抓取前台界面，请快速切到目标 App", Toast.LENGTH_SHORT).show()
            moveTaskToBack(true)
        }
        binding.btnNow.setOnClickListener {
            NodeCaptureBridge.captureNow()
        }

        observeBridge()
    }

    override fun onDestroy() {
        super.onDestroy()
        // 不清理 result，让用户可二次进入查看
    }

    private fun observeBridge() {
        lifecycleScope.launch {
            NodeCaptureBridge.state.combine(NodeCaptureBridge.result) { s, list -> s to list }
                .collect { (state, list) ->
                    when (state) {
                        NodeCaptureBridge.State.IDLE -> renderIdle(list)
                        NodeCaptureBridge.State.ARMED -> renderArmed()
                        NodeCaptureBridge.State.READY -> renderReady(list)
                    }
                }
        }
    }

    private fun renderIdle(list: List<CapturedNode>) {
        if (list.isNotEmpty()) {
            renderReady(list)
            return
        }
        binding.emptyContainer.visibility = View.VISIBLE
        binding.rvNodes.visibility = View.GONE
        binding.tvState.text = "点击下方按钮开始抓取，App 会自动切到后台。\n请在 4 秒内切到目标 App。"
        binding.btnArm.visibility = View.VISIBLE
        binding.btnNow.visibility = View.VISIBLE
    }

    private fun renderArmed() {
        binding.emptyContainer.visibility = View.VISIBLE
        binding.rvNodes.visibility = View.GONE
        binding.tvState.text = "等待抓取中…抓取完成后会通过通知唤起。"
        binding.btnArm.visibility = View.GONE
        binding.btnNow.visibility = View.VISIBLE
    }

    private fun renderReady(list: List<CapturedNode>) {
        if (list.isEmpty()) {
            renderIdle(list)
            return
        }
        binding.emptyContainer.visibility = View.GONE
        binding.rvNodes.visibility = View.VISIBLE
        adapter.submitList(list)
    }

    private fun onPickNode(node: CapturedNode) {
        val intent = Intent(this, RuleEditorActivity::class.java).apply {
            putExtra(RuleEditorActivity.EXTRA_CAPTURED_NODE, node)
        }
        startActivity(intent)
    }
}
