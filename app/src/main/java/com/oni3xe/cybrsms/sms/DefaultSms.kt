package com.oni3xe.cybrsms.sms

import android.app.role.RoleManager
import android.content.Context
import android.os.Build
import android.provider.Telephony

/** API 29+ trusts the SMS role. Older platforms compare the default SMS package. */
internal fun defaultSmsHeld(sdk: Int, roleHeld: Boolean, legacyPackageMatch: Boolean): Boolean =
    if (sdk >= 29) roleHeld else legacyPackageMatch

internal fun Context.holdsDefaultSmsRole(): Boolean {
    val legacy = runCatching { Telephony.Sms.getDefaultSmsPackage(this) == packageName }.getOrDefault(false)
    if (Build.VERSION.SDK_INT < 29) {
        return defaultSmsHeld(Build.VERSION.SDK_INT, roleHeld = false, legacyPackageMatch = legacy)
    }
    // RoleManager.isRoleHeld has thrown on GrapheneOS. A throw must not skip the permission
    // re-read on resume; the legacy default-SMS package is the fallback only in that case.
    val role = runCatching {
        getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_SMS) == true
    }
    if (role.isFailure) return legacy
    return defaultSmsHeld(Build.VERSION.SDK_INT, role.getOrDefault(false), legacyPackageMatch = false)
}
