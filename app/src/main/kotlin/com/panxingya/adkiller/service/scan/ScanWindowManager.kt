package com.zorpan.adkiller.service.scan

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.zorpan.adkiller.util.Constants

/**
 * 扫描窗口 + 冷却 + 稀疏重试统一管理。
 *
 * 行为：
 * - 收到一次 WINDOW_STATE_CHANGED → 若该 (pkg+activity) 在冷却中 → 直接 return；
 * - 否则立即同步触发一次 attempt；失败按 [200,600,1500,3000]ms 调度稀疏重试；
 * - 在 SCAN_WINDOW_MS=6000ms 之后强制结束，写入 COOLDOWN_AFTER_MISS_MS=4000ms 小冷却；
 * - 命中后调用 finishWithHit → 移除所有未触发重试 + 写入 COOLDOWN_AFTER_HIT_MS=30000ms 大冷却；
 * - 服务 onDestroy 调用 shutdown 清理 handler。
 */
class ScanWindowManager(
    private val handler: Handler = Handler(Looper.getMainLooper())
) {
    companion object {
        private const val TAG = "ScanWindowMgr"
    }

    /** sessions：键 → 当前激活会话（取消旧 token 后才会被覆盖）。 */
    private val sessions = HashMap<WindowKey, WindowSession>()
    /** cooldownUntil：键 → 解锁时刻（SystemClock.uptimeMillis 基准）。 */
    private val cooldownUntil = HashMap<WindowKey, Long>()

    /**
     * @param attempt 在 handler 主线程被调用，返回 true 表示已命中规则。
     *                命中后调用方应自行调用 [finishWithHit]。
     */
    fun onWindowStateChanged(key: WindowKey, attempt: () -> Boolean) {
        if (isInCooldown(key)) {
            return
        }

        // 取消旧 session
        sessions.remove(key)?.let { handler.removeCallbacksAndMessages(it.token) }

        val token = Any()
        val session = WindowSession(key, SystemClock.uptimeMillis(), token)
        sessions[key] = session

        // 立即同步尝试一次
        session.attempts = 1
        if (safeAttempt(attempt, key, "first")) {
            finishWithHit(key)
            return
        }

        // 调度稀疏重试
        for ((i, delay) in Constants.RETRY_DELAYS_SPARSE.withIndex()) {
            handler.postAtTime({
                val s = sessions[key]
                if (s !== session || session.finished) return@postAtTime
                session.attempts++
                Log.d(TAG, "retry #${i + 1} for ${key.pkg}/${key.activity.substringAfterLast('.')} (+${delay}ms)")
                if (safeAttempt(attempt, key, "retry${i + 1}")) {
                    finishWithHit(key)
                }
            }, token, SystemClock.uptimeMillis() + delay)
        }

        // 调度窗口超时
        handler.postAtTime({
            val s = sessions[key]
            if (s === session && !session.finished) {
                finishWithMiss(key)
            }
        }, token, SystemClock.uptimeMillis() + Constants.SCAN_WINDOW_MS)
    }

    /** 命中后立即结束扫描，写大冷却并清掉所有未触发任务。 */
    fun finishWithHit(key: WindowKey) {
        val session = sessions.remove(key) ?: return
        if (session.finished) return
        session.finished = true
        handler.removeCallbacksAndMessages(session.token)
        cooldownUntil[key] = SystemClock.uptimeMillis() + Constants.COOLDOWN_AFTER_HIT_MS
        Log.d(TAG, "finishWithHit ${key.pkg} attempts=${session.attempts}")
    }

    /** 窗口超时未命中，写一小段冷却避免高频回弹。 */
    fun finishWithMiss(key: WindowKey) {
        val session = sessions.remove(key) ?: return
        if (session.finished) return
        session.finished = true
        handler.removeCallbacksAndMessages(session.token)
        cooldownUntil[key] = SystemClock.uptimeMillis() + Constants.COOLDOWN_AFTER_MISS_MS
        Log.d(TAG, "finishWithMiss ${key.pkg} attempts=${session.attempts}")
    }

    fun isInCooldown(key: WindowKey): Boolean {
        val until = cooldownUntil[key] ?: return false
        return SystemClock.uptimeMillis() < until
    }

    fun shutdown() {
        sessions.values.forEach { handler.removeCallbacksAndMessages(it.token) }
        sessions.clear()
        cooldownUntil.clear()
    }

    private fun safeAttempt(attempt: () -> Boolean, key: WindowKey, tag: String): Boolean = try {
        attempt()
    } catch (e: Exception) {
        Log.w(TAG, "attempt[$tag] for $key failed: ${e.message}")
        false
    }
}

class WindowSession(
    val key: WindowKey,
    val startUptimeMs: Long,
    val token: Any,
    var attempts: Int = 0,
    var finished: Boolean = false
)
