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

/**
 * v1.1: 한 화면에 더 많이 담기도록 글자를 전반적으로 4~5sp 줄였습니다.
 * 가독성 하한은 10sp로 잡아 labelSmall·bodySmall은 그 아래로 내리지 않았습니다.
 */
val KskTypography = Typography(
    headlineMedium = base(17, 25),
    headlineSmall = base(16, 23),
    titleLarge = base(14, 20),
    titleMedium = base(12, 18),
    titleSmall = base(11, 17),
    bodyLarge = base(12, 18),
    bodyMedium = base(11, 17),
    bodySmall = base(10, 15),
    labelLarge = base(11, 16),
    labelMedium = base(10, 15),
    labelSmall = base(10, 14)
)
