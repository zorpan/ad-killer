package com.zorpan.adkiller.service.capture

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.zorpan.adkiller.R
import com.zorpan.adkiller.service.AdKillerService
import com.zorpan.adkiller.util.Constants
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 节点抓取桥：服务与 UI 之间的进程内单例。
 *
 * 流程：
 * 1. MainActivity 调 [armCapture]，设置延迟 → 调用方再 `moveTaskToBack(true)`；
 * 2. delay 到后自动调用 [AdKillerService.captureCurrentNodes]；
 * 3. 服务把结果灌入 [result] StateFlow，并通过通知唤起用户；
 * 4. 用户点通知打开 NodeCaptureActivity 查看节点。
 */
object NodeCaptureBridge {
    private const val TAG = "NodeCaptureBridge"

    enum class State { IDLE, ARMED, READY }

    private val handler = Handler(Looper.getMainLooper())
    private val token = Any()

    private val _state = MutableStateFlow(State.IDLE)
    val state: StateFlow<State> = _state

    private val _result = MutableStateFlow<List<CapturedNode>>(emptyList())
    val result: StateFlow<List<CapturedNode>> = _result

    private var appContext: Context? = null

    /** 必须先在 App.onCreate 中调用，存全局 Context（仅用于通知）。 */
    fun init(context: Context) {
        appContext = context.applicationContext
        ensureChannel(context.applicationContext)
    }

    /** 装填一次抓取请求；delayMs 后自动执行。 */
    fun armCapture(delayMs: Long = Constants.CAPTURE_DEFAULT_DELAY_MS) {
        handler.removeCallbacksAndMessages(token)
        _state.value = State.ARMED
        _result.value = emptyList()
        handler.postAtTime({ doCapture() }, token, android.os.SystemClock.uptimeMillis() + delayMs)
        Log.i(TAG, "armCapture in ${delayMs}ms")
    }

    /** 立刻抓取（一般用于 ARMED 之外的人工触发）。 */
    fun captureNow() {
        handler.removeCallbacksAndMessages(token)
        doCapture()
    }

    fun cancel() {
        handler.removeCallbacksAndMessages(token)
        _state.value = State.IDLE
    }

    fun clear() {
        _state.value = State.IDLE
        _result.value = emptyList()
    }

    private fun doCapture() {
        val svc = AdKillerService.instance
        if (svc == null) {
            Log.w(TAG, "service not connected, capture skipped")
            _state.value = State.IDLE
            postFailNotification("无障碍服务未启动")
            return
        }
        val nodes = try {
            svc.captureCurrentNodes()
        } catch (e: Exception) {
            Log.w(TAG, "captureCurrentNodes failed: ${e.message}")
            emptyList()
        }
        _result.value = nodes
        _state.value = State.READY
        Log.i(TAG, "captured ${nodes.size} nodes")
        postReadyNotification(nodes.size)
    }

    // ---------------- 通知 ----------------

    private fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(Constants.NOTIFY_CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    Constants.NOTIFY_CHANNEL_ID,
                    "节点抓取",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply { description = "节点抓取完成提示" }
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun postReadyNotification(count: Int) {
        val ctx = appContext ?: return
        val intent = Intent().apply {
            setClassName(ctx, "com.zorpan.adkiller.ui.capture.NodeCaptureActivity")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pi = PendingIntent.getActivity(
            ctx, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(ctx, Constants.NOTIFY_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_add)
            .setContentTitle("已捕获 $count 个节点")
            .setContentText("点击查看并生成跳过规则")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        safeNotify(ctx, notif)
    }

    private fun postFailNotification(msg: String) {
        val ctx = appContext ?: return
        val notif = NotificationCompat.Builder(ctx, Constants.NOTIFY_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_add)
            .setContentTitle("抓取失败")
            .setContentText(msg)
            .setAutoCancel(true)
            .build()
        safeNotify(ctx, notif)
    }

    private fun safeNotify(ctx: Context, notif: android.app.Notification) {
        try {
            NotificationManagerCompat.from(ctx).notify(Constants.NOTIFY_ID_CAPTURE, notif)
        } catch (e: SecurityException) {
            // POST_NOTIFICATIONS 未授权（Android 13+），静默忽略；UI 仍可正常使用
            Log.w(TAG, "notify failed: ${e.message}")
        }
    }
}
