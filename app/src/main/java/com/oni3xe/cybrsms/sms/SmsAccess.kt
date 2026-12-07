package com.oni3xe.cybrsms.sms

import android.Manifest

/**
 * Whether the READ_SMS prompt is shown, and which runtime permissions it may request.
 *
 * The prompt came back after every process start because three checks were split apart
 * (lines at 7746015):
 *
 * 1. The Grant action launched RequestMultiplePermissions with READ_SMS, SEND_SMS,
 *    RECEIVE_SMS, RECEIVE_MMS and RECEIVE_WAP_PUSH together (`SmsScreens.kt:166-174`).
 *    RECEIVE_MMS and RECEIVE_WAP_PUSH are granted with the SMS role, not by that dialog.
 *    On GrapheneOS one of them stays denied, so the contract treats the request as
 *    unfinished and shows the SMS dialog again — including for a READ_SMS grant the
 *    user already gave. Requesting an already-granted permission inside that set
 *    prompts again.
 * 2. The banner was gated only on `checkSelfPermission(READ_SMS)` (`SmsRepository.kt:24`),
 *    in the branch before the default-SMS role (`SmsScreens.kt:306`, role at 313). A role
 *    holder whose runtime bit stays denied was treated as locked.
 * 3. Resume re-read the role (`SmsViewModel.refreshDefaultRole`, line 104) and did not
 *    re-read the permission bits. `hasRead` was published only after the provider query
 *    (line 133) and stayed at the default false (line 49) when that query threw.
 */
internal object SmsAccess {
    const val READ: String = Manifest.permission.READ_SMS
    const val SEND: String = Manifest.permission.SEND_SMS

    /**
     * True when the inbox can be read, so the READ_SMS prompt stays hidden.
     *
     * [providerReadable] is null before this process has tried the provider. A held
     * default-SMS role counts until that attempt fails: on GrapheneOS the role
     * authorizes the read even when the runtime bit is reported denied. After a failed
     * read, only a real READ_SMS grant (or a later successful read) hides the prompt.
     */
    fun readAccess(readGranted: Boolean, defaultRoleHeld: Boolean, providerReadable: Boolean?): Boolean {
        if (readGranted) return true
        if (providerReadable == true) return true
        if (providerReadable == null && defaultRoleHeld) return true
        return false
    }

    fun shouldPromptRead(readGranted: Boolean, defaultRoleHeld: Boolean, providerReadable: Boolean?): Boolean =
        !readAccess(readGranted, defaultRoleHeld, providerReadable)

    /**
     * Runtime permissions that are actually missing and that the dialog can grant.
     * Empty means do not call requestPermissions. RECEIVE_SMS, RECEIVE_MMS and
     * RECEIVE_WAP_PUSH are not included: the SMS role grants them, and leaving one
     * denied in the requested set makes the READ_SMS dialog return on the next start.
     * Already-granted permissions are omitted for the same reason.
     */
    fun missingRuntime(readGranted: Boolean, sendGranted: Boolean): List<String> {
        val missing = ArrayList<String>(2)
        if (!readGranted) missing += READ
        if (!sendGranted) missing += SEND
        return missing
    }
}
