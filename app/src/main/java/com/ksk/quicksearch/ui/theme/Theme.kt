package com.ksk.quicksearch.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val BgColor = Color(0xFF121212)
val CardColor = Color(0xFF1E1E1E)
val ChipColor = Color(0xFF2C2C2C)
val AccentColor = Color(0xFFD84315)
val TextMain = Color(0xFFF2F2F2)
val TextSub = Color(0xFF9E9E9E)
val LineColor = Color(0xFF3A3A3A)

/** 카카오톡 버튼 색(카톡 노랑). */
val KakaoColor = Color(0xFFFEE500)

/** v1.2.1: 검색 버튼 바 — 구글 파랑 · 네이버 초록(고정 색). */
val GoogleBlue = Color(0xFF4285F4)
val NaverGreen = Color(0xFF03C75A)

private val KskColorScheme = darkColorScheme(
    primary = AccentColor,
    onPrimary = Color.White,
    secondary = AccentColor,
    onSecondary = Color.White,
    background = BgColor,
    onBackground = TextMain,
    surface = CardColor,
    onSurface = TextMain,
    surfaceVariant = ChipColor,
    onSurfaceVariant = TextSub,
    outline = LineColor,
    error = Color(0xFFEFA37F),
    onError = Color(0xFF121212)
)

@Composable
fun KskTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = KskColorScheme,
        typography = KskTypography,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(8.dp),
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(18.dp),
            extraLarge = RoundedCornerShape(24.dp)
        ),
        content = content
    )
}
