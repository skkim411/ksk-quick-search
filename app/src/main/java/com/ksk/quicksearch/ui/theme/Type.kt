package com.ksk.quicksearch.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.ksk.quicksearch.R

/** 페이퍼로지 Regular(400) 한 종류만 내장합니다. */
val Paperlogy = FontFamily(Font(R.font.paperlogy_regular, weight = FontWeight.Normal))

private fun base(size: Int, lineHeight: Int) = TextStyle(
    fontFamily = Paperlogy,
    fontWeight = FontWeight.Normal,
    fontSize = size.sp,
    lineHeight = lineHeight.sp
)

val KskTypography = Typography(
    headlineMedium = base(22, 32),
    headlineSmall = base(20, 30),
    titleLarge = base(18, 27),
    titleMedium = base(16, 24),
    titleSmall = base(15, 23),
    bodyLarge = base(16, 24),
    bodyMedium = base(15, 23),
    bodySmall = base(13, 20),
    labelLarge = base(15, 22),
    labelMedium = base(13, 19),
    labelSmall = base(12, 18)
)
