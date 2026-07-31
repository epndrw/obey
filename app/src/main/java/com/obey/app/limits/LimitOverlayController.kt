package com.obey.app.limits

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.obey.app.R
import com.obey.app.data.AppContainer
import com.obey.app.data.limits.BypassReason
import com.obey.app.data.limits.FocusSettings
import com.obey.app.reader.ReaderActivity
import com.obey.app.theme.legibility.TextTone
import com.obey.app.verse.VerseSurface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The limit overlay.
 *
 * TYPE_APPLICATION_OVERLAY, per the architectural rule — the only sanctioned way
 * to draw above another app without AccessibilityService.
 *
 * Built from plain Views rather than Compose: a ComposeView in a Service-owned
 * window needs ViewTree lifecycle/savedstate/viewmodel owners wired by hand, and
 * this window must be as close to un-crashable as possible. If the overlay
 * throws, the user is stuck looking at an app they asked to be interrupted in.
 *
 * PLAY POLICY, NON-NEGOTIABLE: the close affordance is always present and always
 * reachable. An overlay the user cannot escape is the pattern Google associates
 * with malware, and it would get the app removed. Every path out is one tap away.
 */
class LimitOverlayController(
    private val context: Context,
    private val container: AppContainer,
) {

    private val windowManager =
        context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var countdownJob: Job? = null
    private var root: View? = null
    private var shownFor: String? = null

    val isShowing: Boolean get() = root != null

    fun show(packageName: String) {
        if (root != null) return
        if (!Settings.canDrawOverlays(context)) return

        scope.launch {
            val focus = container.settingsRepository.focusSettings.first()
            val verse = withContext(Dispatchers.IO) {
                container.verseRepository.currentVerse(VerseSurface.OVERLAY)
            }
            val plan = container.backgroundAnalyzer.planFor(
                container.backgroundCatalog.backgroundFor(
                    family = container.settingsRepository.themeFamily.first(),
                    mode = container.settingsRepository.backgroundMode.first(),
                    fixedSlug = container.settingsRepository.fixedBackgroundSlug.first(),
                    screenWidth = 1080,
                ),
            )

            val dark = plan.tone == TextTone.DARK
            val textColour = if (dark) Color.parseColor("#0A0A0A") else Color.WHITE
            val backgroundColour = if (dark) Color.WHITE else Color.parseColor("#0A0A0A")

            val view = buildView(
                packageName = packageName,
                verseText = verse?.text,
                verseReference = verse?.reference,
                textColour = textColour,
                backgroundColour = backgroundColour,
                focus = focus,
            )

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                // Focusable so the buttons work and the user can act immediately.
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT,
            ).apply { gravity = Gravity.CENTER }

            runCatching { windowManager.addView(view, params) }
                .onSuccess {
                    root = view
                    shownFor = packageName
                }
        }
    }

    fun hide() {
        countdownJob?.cancel()
        countdownJob = null
        root?.let { view -> runCatching { windowManager.removeView(view) } }
        root = null
        shownFor = null
    }

    // ---- view construction -------------------------------------------------

    private fun buildView(
        packageName: String,
        verseText: String?,
        verseReference: String?,
        textColour: Int,
        backgroundColour: Int,
        focus: FocusSettings,
    ): View {
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(backgroundColour)
            setPadding(dp(32), dp(72), dp(32), dp(48))
        }

        // Calm, factual, and that is all. No blame, no streak lost, no "you failed".
        column.addView(
            TextView(context).apply {
                text = context.getString(R.string.overlay_reached_limit)
                textSize = 20f
                setTextColor(textColour)
            },
        )

        if (verseText != null) {
            column.addView(
                TextView(context).apply {
                    text = verseText
                    textSize = 17f
                    setLineSpacing(dp(6).toFloat(), 1f)
                    setTextColor(textColour)
                    setPadding(0, dp(28), 0, 0)
                },
            )
            column.addView(
                TextView(context).apply {
                    text = verseReference?.uppercase()
                    textSize = 12f
                    letterSpacing = 0.16f
                    setTextColor(textColour)
                    alpha = 0.6f
                    setPadding(0, dp(12), 0, 0)
                },
            )
        }

        val actions = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(40), 0, 0)
        }

        if (focus.allowRead) {
            actions.addView(
                actionButton(
                    context.getString(R.string.overlay_read_for, focus.readMinutes),
                    textColour,
                ) { startReadToContinue(packageName, focus.readMinutes) },
            )
        }

        if (focus.allowWait) {
            val waitButton = actionButton(
                context.getString(R.string.overlay_wait, focus.waitSeconds),
                textColour,
            ) {}
            actions.addView(waitButton)
            waitButton.setOnClickListener {
                startCountdown(packageName, focus.waitSeconds, waitButton, textColour)
            }
        }

        column.addView(actions)

        val frame = FrameLayout(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
            addView(column)
        }

        // The mandatory escape hatch. Top-right, always visible, always enabled,
        // never behind a delay. Play policy requires this and it is also simply
        // the decent thing to do.
        frame.addView(
            TextView(context).apply {
                text = context.getString(R.string.overlay_close)
                textSize = 26f
                setTextColor(textColour)
                setPadding(dp(20), dp(20), dp(20), dp(20))
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.END,
                ).apply { topMargin = dp(24) }
                setOnClickListener { confirmClose(packageName, textColour, backgroundColour) }
            },
        )
        return frame
    }

    private fun actionButton(label: String, textColour: Int, onClick: () -> Unit): Button {
        val density = context.resources.displayMetrics.density
        return Button(context).apply {
            text = label
            isAllCaps = false
            textSize = 16f
            setTextColor(textColour)
            background = GradientDrawable().apply {
                cornerRadius = 4 * density
                setStroke((1 * density).toInt(), textColour)
                setColor(Color.TRANSPARENT)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = (12 * density).toInt() }
            setOnClickListener { onClick() }
        }
    }

    // ---- dismissal paths ---------------------------------------------------

    /** (a) Read to continue: hand off to the reader; the grant is earned there. */
    private fun startReadToContinue(packageName: String, minutes: Int) {
        ReadToContinue.begin(packageName, minutes)
        runCatching {
            context.startActivity(
                Intent(context, ReaderActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            )
        }
        hide()
    }

    /** (b) Wait it out: the button becomes the countdown, then grants and closes. */
    private fun startCountdown(
        packageName: String,
        seconds: Int,
        button: Button,
        textColour: Int,
    ) {
        if (countdownJob != null) return
        button.isEnabled = false
        button.alpha = 0.7f

        countdownJob = scope.launch {
            var remaining = seconds
            while (remaining > 0 && isActive) {
                button.text = context.getString(R.string.overlay_wait_counting, remaining)
                delay(1_000)
                remaining--
            }
            if (!isActive) return@launch
            grantAndDismiss(packageName, WAIT_BYPASS_MILLIS, BypassReason.WAITED)
        }
    }

    /** (c) Close: one calm question, then the user picks how long they want. */
    private fun confirmClose(packageName: String, textColour: Int, backgroundColour: Int) {
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        val existing = root ?: return
        val overlayFrame = existing as? FrameLayout ?: return

        val sheet = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(backgroundColour)
            setPadding(dp(32), dp(32), dp(32), dp(48))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM,
            )

            // One question, asked plainly. No guilt, no "are you sure you want to
            // give up", no pre-selected discouraging option.
            addView(
                TextView(context).apply {
                    text = context.getString(R.string.overlay_close_question)
                    textSize = 18f
                    setTextColor(textColour)
                    setPadding(0, 0, 0, dp(20))
                },
            )

            FocusSettings.CLOSE_BYPASS_MINUTES.forEach { minutes ->
                addView(
                    actionButton(
                        context.getString(R.string.overlay_bypass_minutes, minutes),
                        textColour,
                    ) {
                        grantAndDismiss(
                            packageName,
                            minutes * 60_000L,
                            BypassReason.CLOSED,
                        )
                    },
                )
            }

            addView(
                actionButton(
                    context.getString(R.string.overlay_bypass_today),
                    textColour,
                ) { grantAndDismiss(packageName, millisUntilMidnight(), BypassReason.CLOSED) },
            )
        }

        overlayFrame.addView(sheet)
    }

    private fun grantAndDismiss(packageName: String, durationMillis: Long, reason: BypassReason) {
        scope.launch {
            withContext(Dispatchers.IO) {
                container.limitsRepository.grantBypass(packageName, durationMillis, reason)
            }
            hide()
        }
    }

    private fun millisUntilMidnight(): Long {
        val now = java.time.LocalDateTime.now()
        val midnight = now.toLocalDate().plusDays(1).atStartOfDay()
        return java.time.Duration.between(now, midnight).toMillis()
    }

    private companion object {
        /** Sitting through the countdown buys a short breather, not the day. */
        const val WAIT_BYPASS_MILLIS = 5 * 60_000L
    }
}
