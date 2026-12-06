package io.github.ygpatch.mocklocation.util

import android.app.AppOpsManager
import android.content.Context
import android.os.Build
import android.os.Process

/** 判断本应用是否已被选为「模拟位置信息应用」 */
@Suppress("DEPRECATION") // Android 10 以下走 checkOpNoThrow
fun isMockLocationAppSelected(context: Context): Boolean {
    val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
    return runCatching {
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_MOCK_LOCATION,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_MOCK_LOCATION,
                Process.myUid(),
                context.packageName
            )
        }
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)
}
