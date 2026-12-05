package com.ksk.quicksearch.data

import java.text.Collator
import java.util.Locale

/**
 * 결과 목록 정렬 (v1.1.5).
 *
 * "전체 보기" 바텀시트는 검색 점수(제목 일치 · 최근 조회) 대신 **이름순**으로 보여 줍니다.
 * 한글은 가나다, 영문은 ABC 순이 되도록 `Collator(Locale.KOREAN)`을 씁니다.
 * 순수 JVM 코드라 단위 테스트로 그대로 확인할 수 있습니다.
 */
object HitSort {

    /** 제목 이름순(가나다·ABC). 제목이 같으면 부제로 한 번 더 정렬해 순서를 고정합니다. */
    fun byName(hits: List<Hit>): List<Hit> {
        if (hits.size < 2) return hits
        val collator = Collator.getInstance(Locale.KOREAN)
        collator.strength = Collator.PRIMARY
        return hits.sortedWith { a, b ->
            val compared = collator.compare(a.title, b.title)
            if (compared != 0) {
                compared
            } else {
                collator.compare(a.subtitle, b.subtitle)
            }
        }
    }
}
