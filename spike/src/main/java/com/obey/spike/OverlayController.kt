package com.obey.spike

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Draws the full-screen "IT WORKS" overlay on top of whatever app is running.
 *
 * Deliberately built from plain Views rather than Compose: a ComposeView hosted
 * in a Service-owned window needs ViewTree{Lifecycle,SavedStateRegistry,ViewModelStore}Owner
 * wired up by hand, which is a lot of ceremony for a proof of concept. The real
 * app can invest in that later; here the point is only to prove the window type.
 *
 * All methods must be called on the main thread.
 */
class OverlayController(private val context: Context) {

    private val windowManager =
        context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var overlayView: View? = null

    val isShowing: Boolean get() = overlayView != null

    fun show(onClose: () -> Unit) {
        if (overlayView != null) return
        if (!Settings.canDrawOverlays(context)) return

        val root = buildOverlayView { hide(); onClose() }

        // TYPE_APPLICATION_OVERLAY is the only legal "draw on top" type from
        // API 26 onward -- the old TYPE_SYSTEM_ALERT / TYPE_PHONE types were
        // removed in Oreo. Our minSdk is 26, so we never need the legacy path.
        @Suppress("DEPRECATION")
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_SYSTEM_ALERT
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            // No FLAG_NOT_FOCUSABLE: we want the close button to be clickable and
            // the overlay to actually take input, which is the whole point of a
            // blocking screen.
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.CENTER
        }

        windowManager.addView(root, params)
        overlayView = root
    }

    fun hide() {
        overlayView?.let { view ->
            runCatching { windowManager.removeView(view) }
            overlayView = null
        }
    }

    private fun buildOverlayView(onClose: () -> Unit): View =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.WHITE)

            addView(
                TextView(context).apply {
                    text = context.getString(R.string.overlay_it_works)
                    textSize = 48f
                    setTextColor(Color.parseColor("#0A0A0A"))
                    gravity = Gravity.CENTER
                },
            )

            addView(
                Button(context).apply {
                    text = context.getString(R.string.overlay_close)
                    setOnClickListener { onClose() }
                },
            )
        }
}
