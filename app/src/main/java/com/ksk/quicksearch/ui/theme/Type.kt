package com.ksk.quicksearch.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * v1.2.0: 앱에 넣어 둔 페이퍼로지 대신 **시스템 기본 폰트**(FontFamily.Default)를 따릅니다.
 * 기기에서 고른 글꼴이 그대로 검색 결과에 적용됩니다.
 */
val SystemFont = FontFamily.Default

private fun base(size: Int, lineHeight: Int) = TextStyle(
    fontFamily = SystemFont,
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
