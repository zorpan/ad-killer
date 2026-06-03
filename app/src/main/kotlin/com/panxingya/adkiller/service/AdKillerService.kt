package com.zorpan.adkiller.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.SharedPreferences
import android.graphics.Rect
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.zorpan.adkiller.App
import com.zorpan.adkiller.engine.RuleEngine
import com.zorpan.adkiller.service.capture.CapturedNode
import com.zorpan.adkiller.service.capture.NodeCaptureBridge
import com.zorpan.adkiller.service.scan.ScanWindowManager
import com.zorpan.adkiller.service.scan.WindowKey
import com.zorpan.adkiller.util.Constants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * AdKiller 无障碍服务：仅订阅 WINDOW_STATE_CHANGED，使用 ScanWindowManager 控制
 * 6 秒扫描窗口 + 命中即停 + (pkg+activity) 冷却，达到极低空闲功耗。
 */
class AdKillerService : AccessibilityService() {
    companion object {
        private const val TAG = "AdKillerService"
        var instance: AdKillerService? = null
            private set
    }

    private val ruleEngine = RuleEngine()
    private val eventDispatcher = EventDispatcher()
    private val scanManager = ScanWindowManager()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var currentActivity: String? = null
    private var prefs: SharedPreferences? = null
    private var observeJob: Job? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        prefs = getSharedPreferences(Constants.PREFS_NAME, MODE_PRIVATE)
        Log.i(TAG, "=== AdKiller Service Connected ===")
        prefs?.edit()?.putBoolean(Constants.KEY_SERVICE_RUNNING, true)?.apply()

        observeJob = serviceScope.launch {
            val app = application as App
            app.repository.observeAll().collectLatest { rules ->
                ruleEngine.updateRules(rules)
                val activePackages = rules.filter { it.enabled && it.packageName != Constants.WILDCARD_PACKAGE }
                    .map { it.packageName }.toSet()
                val hasWildcard = rules.any { it.enabled && it.packageName == Constants.WILDCARD_PACKAGE }
                eventDispatcher.updateActivePackages(activePackages, hasWildcard)
                updatePackageFilter(activePackages, hasWildcard)
                Log.i(TAG, "Rules loaded: total=${rules.size}, pkgs=${activePackages.size}, wildcard=$hasWildcard")
            }
        }
    }

    private fun updatePackageFilter(activePackages: Set<String>, hasWildcard: Boolean) {
        val info = serviceInfo ?: return
        // 仅在无通配规则时设置白名单；存在通配则必须 null（监听全部应用）
        info.packageNames = if (hasWildcard || activePackages.isEmpty()) {
            null
        } else {
            activePackages.toTypedArray()
        }
        info.notificationTimeout = 100
        info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        info.flags = AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS or
                AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        serviceInfo = info
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

        val packageName = event.packageName?.toString() ?: return
        val className = event.className?.toString() ?: return
        // 过滤非 Activity（Toast / 子窗口 className 一般不含点）
        if (!className.contains(".")) return

        // 黑名单（launcher / IME / systemui 切换）
        if (EventDispatcher.isBlacklistedPackage(packageName)) return

        if (!eventDispatcher.shouldProcess(event)) return

        currentActivity = className
        ruleEngine.resetTriggerCount(packageName)

        val key = WindowKey(packageName, className)
        Log.d(TAG, "STATE: ${key.pkg}/${className.substringAfterLast('.')}")

        scanManager.onWindowStateChanged(key) {
            tryMatchAllWindows(packageName)
        }
    }

    private fun tryMatchAllWindows(packageName: String): Boolean {
        val roots = mutableListOf<AccessibilityNodeInfo>()
        try {
            for (window in windows.orEmpty()) {
                window.root?.let { roots.add(it) }
            }
        } catch (e: Exception) {
            Log.d(TAG, "getWindows() failed: ${e.message}")
        }
        if (roots.isEmpty()) {
            rootInActiveWindow?.let { roots.add(it) }
        }
        if (roots.isEmpty()) return false

        for (root in roots) {
            if (tryMatchOnNode(packageName, root)) return true
        }
        return false
    }

    private fun tryMatchOnNode(packageName: String, root: AccessibilityNodeInfo): Boolean {
        return try {
            val match = ruleEngine.findMatch(packageName, root, currentActivity)
            if (match != null) {
                Log.i(TAG, ">>> MATCH: rule='${match.rule.name}', action=${match.rule.action}")
                val success = NodeActionExecutor.execute(this, match.matchedNode, match.rule.action)
                if (success) {
                    eventDispatcher.recordAction(packageName)
                    incrementSkipCount()
                    Log.i(TAG, ">>> SKIP SUCCESS: ${match.rule.name}")
                    true
                } else {
                    Log.w(TAG, ">>> ACTION FAILED: ${match.rule.name}")
                    false
                }
            } else {
                false
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error in tryMatchOnNode: ${e.message}")
            false
        }
    }

    // ---------------- 节点抓取（供 NodeCaptureBridge 调用） ----------------

    fun captureCurrentNodes(): List<CapturedNode> {
        val out = ArrayList<CapturedNode>(64)
        try {
            val roots = mutableListOf<AccessibilityNodeInfo>()
            for (window in windows.orEmpty()) {
                window.root?.let { roots.add(it) }
            }
            if (roots.isEmpty()) rootInActiveWindow?.let { roots.add(it) }
            for ((i, root) in roots.withIndex()) {
                collectNodes(root, 0, "$i", out)
                if (out.size >= Constants.CAPTURE_MAX_NODES) break
            }
        } catch (e: Exception) {
            Log.w(TAG, "captureCurrentNodes failed: ${e.message}")
        }
        // 排序：可点击 + 可见优先；text 非空次之；深度浅优先
        return out.sortedWith(
            compareByDescending<CapturedNode> { it.clickable && it.visible }
                .thenByDescending { !it.text.isNullOrBlank() }
                .thenBy { it.depth }
        )
    }

    private fun collectNodes(
        node: AccessibilityNodeInfo?,
        depth: Int,
        path: String,
        out: ArrayList<CapturedNode>
    ) {
        if (node == null) return
        if (depth > Constants.CAPTURE_MAX_DEPTH) return
        if (out.size >= Constants.CAPTURE_MAX_NODES) return

        // 只采集"有意义"的节点：有 text / desc / viewId / clickable
        val text = node.text?.toString()
        val desc = node.contentDescription?.toString()
        val viewId = node.viewIdResourceName
        val hasContent = !text.isNullOrBlank() || !desc.isNullOrBlank() || !viewId.isNullOrBlank() || node.isClickable
        if (hasContent) {
            val bounds = Rect()
            try { node.getBoundsInScreen(bounds) } catch (_: Exception) {}
            out.add(
                CapturedNode(
                    packageName = node.packageName?.toString() ?: "",
                    className = node.className?.toString() ?: "",
                    text = text?.take(200),
                    description = desc?.take(200),
                    viewId = viewId,
                    clickable = node.isClickable,
                    visible = try { node.isVisibleToUser } catch (_: Exception) { false },
                    bounds = bounds,
                    depth = depth,
                    indexPath = path
                )
            )
        }

        for (i in 0 until node.childCount) {
            collectNodes(node.getChild(i), depth + 1, "$path.$i", out)
        }
    }

    private fun incrementSkipCount() {
        prefs?.let { p ->
            val today = java.time.LocalDate.now().toString()
            val savedDate = p.getString(Constants.KEY_TODAY_DATE, "")
            val count = if (savedDate == today) p.getInt(Constants.KEY_TODAY_SKIPPED, 0) else 0
            p.edit().putString(Constants.KEY_TODAY_DATE, today).putInt(Constants.KEY_TODAY_SKIPPED, count + 1).apply()
        }
    }

    override fun onInterrupt() { Log.w(TAG, "Service interrupted") }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        scanManager.shutdown()
        NodeCaptureBridge.cancel()
        observeJob?.cancel()
        serviceScope.cancel()
        prefs?.edit()?.putBoolean(Constants.KEY_SERVICE_RUNNING, false)?.apply()
        Log.i(TAG, "Service destroyed")
    }
}
