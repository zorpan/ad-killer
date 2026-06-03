package com.zorpan.adkiller.util

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable

data class AppInfo(
    val packageName: String,
    val appName: String,
    val icon: Drawable?
)

object PackageUtil {

    fun getInstalledApps(context: Context): List<AppInfo> {
        val pm = context.packageManager
        val packages = pm.getInstalledPackages(PackageManager.GET_META_DATA)
        return packages
            .filter { it.applicationInfo != null }
            .map { pkgInfo ->
                AppInfo(
                    packageName = pkgInfo.packageName,
                    appName = pm.getApplicationLabel(pkgInfo.applicationInfo).toString(),
                    icon = try { pm.getApplicationIcon(pkgInfo.applicationInfo) } catch (_: Exception) { null }
                )
            }
            .sortedBy { it.appName.lowercase() }
    }
}
