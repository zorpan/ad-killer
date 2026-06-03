package com.zorpan.adkiller.service

import android.view.accessibility.AccessibilityEvent
import com.zorpan.adkiller.util.Constants

/**
 * 事件预过滤器：在交给 ScanWindowManager 之前过滤明显无效的事件。
 * 真正的频次控制 / 重试调度交由 [com.zorpan.adkiller.service.scan.ScanWindowManager] 完成。
 */
class EventDispatcher {
    private val lastActionTime = HashMap<String, Long>()
    private var activePackages: Set<String> = emptySet()
    private var hasWildcard = false

    companion object {
        /** 静态黑名单：launcher / IME / SystemUI 等。 */
        fun isBlacklistedPackage(pkg: String): Boolean {
            for (prefix in Constants.SYSTEM_BLACKLIST_PREFIXES) {
                if (pkg.startsWith(prefix)) return true
            }
            return false
        }
    }

    fun updateActivePackages(packages: Set<String>, hasWildcard: Boolean) {
        activePackages = packages
        this.hasWildcard = hasWildcard
    }

    fun shouldProcess(event: AccessibilityEvent): Boolean {
        // 只接受 STATE 事件（onAccessibilityEvent 已先过滤一次，保留双重保险）
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return false
        val packageName = event.packageName?.toString() ?: return false

        if (isBlacklistedPackage(packageName)) return false

        // 白名单：无通配 → 只放行已配置包名
        if (!hasWildcard && !activePackages.contains(packageName)) return false

        return true
    }

    fun recordAction(packageName: String) {
        lastActionTime[packageName] = System.currentTimeMillis()
    }
}
