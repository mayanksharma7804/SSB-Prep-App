package com.ssbprep.core.billing

import android.content.Context
import android.os.Build

/**
 * True when this copy was installed by the Google Play Store. Play copies must sell digital
 * content (practice sets) through Play Billing; copies shared as an APK can't use Play Billing at
 * all, so they pay through Razorpay instead.
 */
fun isInstalledFromPlay(context: Context): Boolean = runCatching {
    val pm = context.packageManager
    val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        pm.getInstallSourceInfo(context.packageName).installingPackageName
    } else {
        @Suppress("DEPRECATION") pm.getInstallerPackageName(context.packageName)
    }
    installer == "com.android.vending"
}.getOrDefault(false)
