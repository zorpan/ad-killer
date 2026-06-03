package com.zorpan.adkiller.service.scan

/**
 * 一次扫描会话的唯一键：包名 + Activity 类名。
 * 不同 Activity 各自计冷却；同一 Activity 重入查冷却。
 */
data class WindowKey(val pkg: String, val activity: String)
