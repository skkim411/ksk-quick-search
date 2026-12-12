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

/** v1.2.2: 검색창 위 세로 버튼 — 네이버 초록(지도·증권·쇼핑). 구글은 앱 포인트 색(#D84315)을 씁니다. */
val NaverGreen = Color(0xFF03C75A)

/** v1.2.3: 우측 레일 — 감지된 검색 앱 파랑. */
val AppLinkBlue = Color(0xFF64B5F6)

/**
 * v1.2.8: 우측 레일의 여울·솔이 캐릭터 색.
 * 여울은 `ㅍ` + 연분홍(#FFB6C1), 솔이는 `ㄹ` + 하늘색(#4FC3F7)입니다.
 */
val YeoulPink = Color(0xFFFFB6C1)
val SoliSky = Color(0xFF4FC3F7)

/**
 * v1.2.23: 우측 레일의 구글 할 일(Google Tasks) 버튼 색 — 구글 할 일 파랑.
 * 솔이 자리에 들어가지만, 같은 구글이라도 검색은 앱 포인트 오렌지(#D84315)를 그대로 두고
 * 할 일은 그 서비스의 파랑으로 구분합니다.
 */
val GoogleTasksBlue = Color(0xFF2684FC)

/** v1.2.4: 국가법령정보(law.go.kr) 버튼 포인트 색 — 인디고. */
val LawIndigo = Color(0xFF5C6BC0)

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
