package com.obey.app.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** The oversized day-of-week wordmark: 96-120sp, ultra-thin, wide tracking. */
val WordmarkStyle = TextStyle(
    fontSize = 112.sp,
    fontWeight = FontWeight.Thin,
    letterSpacing = 4.sp,
)

/** The time / date / temperature line overlaid across the wordmark. */
val OverlayLineStyle = TextStyle(
    fontSize = 13.sp,
    fontWeight = FontWeight.Normal,
    letterSpacing = 3.sp,
)

/** Plain-text app list entries, no icons. Shared by the home list and search. */
val AppListItemStyle = TextStyle(
    fontSize = 20.sp,
    fontWeight = FontWeight.Normal,
)
