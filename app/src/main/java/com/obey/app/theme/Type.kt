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
 * Inter, bundled as a variable font (SIL Open Font License).
 *
 * One 856KB file covers every weight, which is why the variable version is used
 * rather than shipping four static cuts. Variable-font axes need API 26, which
 * is our minSdk exactly.
 */
@OptIn(ExperimentalTextApi::class)
private fun inter(weight: Int) = Font(
    resId = R.font.inter,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val Inter = FontFamily(
    inter(200),
    inter(400),
    inter(500),
    inter(600),
    inter(700),
)

/**
 * The oversized day-of-week wordmark.
 *
 * Deliberately still light while everything else went bold: it is a watermark
 * sitting behind the status line, and at 112sp a bold weight would swamp the
 * screen and fight the very text drawn across it. The brief calls for an
 * ultra-thin geometric mark, and this is the one place thin earns its keep.
 */
val WordmarkStyle = TextStyle(
    fontFamily = Inter,
    fontSize = 112.sp,
    fontWeight = FontWeight(200),
    letterSpacing = 4.sp,
)

/** The time / date line. Bold enough to hold up over a photograph. */
val OverlayLineStyle = TextStyle(
    fontFamily = Inter,
    fontSize = 13.sp,
    fontWeight = FontWeight.Bold,
    letterSpacing = 3.sp,
)

/** Plain-text app list entries, no icons. Shared by the home list and search. */
val AppListItemStyle = TextStyle(
    fontFamily = Inter,
    fontSize = 20.sp,
    fontWeight = FontWeight.Bold,
)

/** The verse. Semi-bold: heavy enough to read over an image, not shouty. */
val VerseTextStyle = TextStyle(
    fontFamily = Inter,
    fontSize = 17.sp,
    fontWeight = FontWeight.SemiBold,
    lineHeight = 17.sp * 1.6f,
)

/** The verse reference: small, wide, and bold. */
val VerseReferenceStyle = TextStyle(
    fontFamily = Inter,
    fontSize = 12.sp,
    fontWeight = FontWeight.Bold,
    letterSpacing = 2.sp,
)
