package com.zorpan.adkiller.util

object Constants {
    const val PREFS_NAME = "adkiller_prefs"
    const val KEY_TODAY_SKIPPED = "today_skipped"
    const val KEY_TODAY_DATE = "today_date"
    const val KEY_SERVICE_RUNNING = "service_running"
    const val KEY_LAST_EVENT_TIME = "last_event_time"
    const val WILDCARD_PACKAGE = "*"
    const val DEFAULT_COOLDOWN_MS = 150L
    const val DEFAULT_RULE_COOLDOWN_MS = 5000L
    const val DEFAULT_MAX_TRIGGER = 3
    const val DEFAULT_PRIORITY = 100

    // 低功耗扫描参数
    const val SCAN_WINDOW_MS = 6_000L            // 单次扫描时间窗
    const val COOLDOWN_AFTER_HIT_MS = 30_000L    // 命中后同 (pkg+activity) 大冷却
    const val COOLDOWN_AFTER_MISS_MS = 4_000L    // 未命中后小冷却避免回弹
    val RETRY_DELAYS_SPARSE = longArrayOf(200, 600, 1500, 3000)

    // 系统包黑名单（启动 IME / launcher / SystemUI 切换时不触发扫描）
    val SYSTEM_BLACKLIST_PREFIXES = setOf(
        // 自身包名 —— 避免规则编辑器 / 主页里的"跳过"文案被自己点击
        "com.zorpan.adkiller",
        "com.android.systemui",
        "com.android.launcher",
        "com.miui.home",
        "com.huawei.android.launcher",
        "com.oneplus.launcher",
        "com.sec.android.app.launcher",
        "com.bbk.launcher2",       // vivo
        "com.realme.launcher",
        "com.oppo.launcher",
        "com.vivo.upslide",
        "com.heytap.launcher",
        // 常见输入法
        "com.baidu.input",
        "com.sohu.inputmethod.sogou",
        "com.iflytek.inputmethod",
        "com.tencent.qqpinyin",
        "com.google.android.inputmethod",
        "com.android.inputmethod"
    )

    // 节点捕获参数
    const val CAPTURE_MAX_NODES = 200
    const val CAPTURE_MAX_DEPTH = 12
    const val CAPTURE_DEFAULT_DELAY_MS = 4_000L

    // Bridge / Intent extras
    const val NOTIFY_CHANNEL_ID = "adkiller_capture"
    const val NOTIFY_ID_CAPTURE = 1001
}
