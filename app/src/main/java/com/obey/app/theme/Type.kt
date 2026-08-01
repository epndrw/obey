package com.obey.app.theme

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.obey.app.R

/**
 * Montserrat, bundled as a variable font (SIL Open Font License).
 *
 * One 727KB file covers every weight the app uses, which is why the variable
 * cut is preferred over shipping four statics. Variable-font axes need API 26,
 * which is our minSdk exactly.
 */
@OptIn(ExperimentalTextApi::class)
private fun montserrat(weight: Int) = Font(
    resId = R.font.montserrat,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val Montserrat = FontFamily(
    montserrat(300),
    montserrat(400),
    montserrat(500),
    montserrat(600),
    montserrat(700),
)

/** The large clock at the top of the home screen. */
val ClockStyle = TextStyle(
    fontFamily = Montserrat,
    fontSize = 56.sp,
    fontWeight = FontWeight.Light,
    letterSpacing = (-1).sp,
)

/** The small "day, date, battery" line directly under the clock. */
val StatusLineStyle = TextStyle(
    fontFamily = Montserrat,
    fontSize = 13.sp,
    fontWeight = FontWeight.Medium,
)

/** Plain-text app entries, no icons. Shared by the home slots and search. */
val AppListItemStyle = TextStyle(
    fontFamily = Montserrat,
    fontSize = 22.sp,
    fontWeight = FontWeight.Medium,
)

/** The verse itself. */
val VerseTextStyle = TextStyle(
    fontFamily = Montserrat,
    fontSize = 19.sp,
    fontWeight = FontWeight.Medium,
    lineHeight = 19.sp * 1.45f,
)

/** The verse reference, quieter and smaller. */
val VerseReferenceStyle = TextStyle(
    fontFamily = Montserrat,
    fontSize = 13.sp,
    fontWeight = FontWeight.Normal,
)

/** Section headings and rows inside the settings sheet. */
val SheetRowStyle = TextStyle(
    fontFamily = Montserrat,
    fontSize = 18.sp,
    fontWeight = FontWeight.Medium,
)

val SheetCaptionStyle = TextStyle(
    fontFamily = Montserrat,
    fontSize = 13.sp,
    fontWeight = FontWeight.Normal,
)

/**
 * Kept so older screens still compile while the redesign lands. The oversized
 * day-of-week wordmark is gone from the home screen: the reference design puts
 * a large clock there instead, and the two cannot share that space.
 */
val WordmarkStyle = ClockStyle
val OverlayLineStyle = StatusLineStyle
