package com.obey.app.verse

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.obey.app.data.verse.DisplayVerse
import com.obey.app.theme.legibility.LegibilityPlan
import com.obey.app.theme.legibility.TextTone

/** Composition constants from the design brief. */
private val HORIZONTAL_MARGIN = 32.dp
private val BOTTOM_PADDING = 56.dp
private const val MAX_LINES = 4
private const val CROSSFADE_MILLIS = 400

/**
 * The verse in the reserved bottom third.
 *
 * Colour, scrim and blur all come from [plan]; this composable renders the
 * decision, it never makes it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VerseBlock(
    verse: DisplayVerse?,
    plan: LegibilityPlan,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val textColour = if (plan.tone == TextTone.DARK) Color(0xFF0A0A0A) else Color.White
    val scrimColour = if (plan.tone == TextTone.DARK) Color.White else Color.Black

    // A soft drop shadow in the OPPOSITE tone to the text. The scrim already
    // guarantees the WCAG ratio; this is what makes the verse feel lifted off a
    // photograph rather than printed flat onto it. Size is untouched.
    val lift = Shadow(
        color = (if (plan.tone == TextTone.DARK) Color.White else Color.Black)
            .copy(alpha = 0.55f),
        offset = Offset(0f, 2f),
        blurRadius = 10f,
    )

    Box(modifier = modifier.fillMaxSize()) {
        if (plan.scrimAlpha > 0f) {
            // Vertical gradient: transparent at the top of the band, strongest
            // behind the text, so it reads as light falling off rather than a
            // panel pasted over the photo.
            //
            // The blur is applied to the scrim band, not to the text -- blurring
            // the text would defeat the entire point. Modifier.blur is a no-op
            // below API 31, which is safe because the analyzer already raises the
            // scrim floor when blur is unavailable.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .blur(plan.blurRadiusDp.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                scrimColour.copy(alpha = 0f),
                                scrimColour.copy(alpha = plan.scrimAlpha * 0.7f),
                                scrimColour.copy(alpha = plan.scrimAlpha),
                            ),
                        ),
                    ),
            )
        }

        AnimatedContent(
            targetState = verse,
            transitionSpec = {
                // Cross-fade only. No slide, no bounce.
                fadeIn(tween(CROSSFADE_MILLIS)) togetherWith fadeOut(tween(CROSSFADE_MILLIS))
            },
            label = "verse",
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = HORIZONTAL_MARGIN)
                .padding(bottom = BOTTOM_PADDING),
        ) { current ->
            if (current == null) {
                Box(Modifier.fillMaxWidth())
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(onClick = onClick, onLongClick = onLongClick),
                ) {
                    Text(
                        text = current.text,
                        color = textColour,
                        fontSize = 17.sp,
                        lineHeight = 17.sp * 1.6f,
                        fontWeight = FontWeight.Light,
                        style = LocalTextStyle.current.copy(shadow = lift),
                        maxLines = MAX_LINES,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = current.reference.uppercase(),
                        color = textColour.copy(alpha = 0.6f),
                        fontSize = 12.sp,
                        letterSpacing = 2.sp,
                        style = LocalTextStyle.current.copy(shadow = lift),
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }
        }
    }
}
