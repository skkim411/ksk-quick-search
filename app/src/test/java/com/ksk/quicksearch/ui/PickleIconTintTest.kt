package com.ksk.quicksearch.ui

import androidx.compose.ui.graphics.Color
import com.ksk.quicksearch.ui.theme.SoliSky
import com.ksk.quicksearch.ui.theme.YeoulPink
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * v1.2.9: 우측 레일 여울·솔이 버튼이 피클 앱 원본 아이콘에 입히는 **색**을 못 박아 둡니다.
 *
 * 색이 바뀌면 실제 그려지는 결과도 바뀌므로, 지정된 값(여울 연분홍 · 솔이 하늘색)을
 * 여기서 지키고 그려진 픽셀은 [RailScreenshotTest] 가 확인합니다.
 */
class PickleIconTintTest {

    @Test
    fun `여울은 연분홍 FFB6C1 이다`() {
        assertEquals(Color(0xFFFFB6C1), YeoulPink)
    }

    @Test
    fun `솔이는 하늘색 4FC3F7 이다`() {
        assertEquals(Color(0xFF4FC3F7), SoliSky)
    }
}
