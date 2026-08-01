package com.obey.app.launcher

import android.content.Context
import android.content.Intent
import android.provider.ContactsContract
import android.provider.MediaStore
import android.widget.Toast
import com.obey.app.R

/**
 * System destinations reachable by gesture.
 *
 * Each has a fallback chain and each ends in a toast rather than a crash: on a
 * launcher, an unhandled ActivityNotFoundException would look like the phone
 * itself is broken.
 *
 * These deliberately do NOT pre-check with resolveActivity(). Package visibility
 * on API 30+ would make that return null for apps we haven't declared in
 * <queries>, even when they exist. Trying and catching is both simpler and more
 * accurate.
 */
object LauncherIntents {

    fun openCamera(context: Context) {
        val launched = startFirstAvailable(
            context,
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
            Intent(MediaStore.ACTION_IMAGE_CAPTURE),
        )
        if (!launched) context.toast(R.string.gesture_no_camera)
    }

    /**
     * The phone's own dialler, for calling or typing a number.
     *
     * ACTION_DIAL first: it resolves to whatever the user has set as their
     * default phone app, which is the point. The contacts list is the fallback
     * for tablets and other devices with no dialler at all.
     */
    fun openDialer(context: Context) {
        val launched = startFirstAvailable(
            context,
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI),
        )
        if (!launched) context.toast(R.string.gesture_no_contacts)
    }

    private fun startFirstAvailable(context: Context, vararg candidates: Intent): Boolean {
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(intent) }.isSuccess) return true
        }
        return false
    }

    private fun Context.toast(resId: Int) {
        Toast.makeText(this, resId, Toast.LENGTH_SHORT).show()
    }
}
