package com.ksk.quicksearch.search

import com.ksk.quicksearch.core.Kind
import com.ksk.quicksearch.data.Section

/**
 * 검색 결과 섹션 순서 (v1.2.0).
 *
 * 전화번호를 쳤을 때 `전화·문자` 가 맨 위로 오고, 그 다음은 **앱 → 연락처 → 노션 → 드라이브 →
 * 북마크 → 파일 → 문자 → 통화기록** 순입니다. 자주 쓰는 "바로 실행·전화"가 위로 오도록 정한
 * 순서이고, `SearchEngine` 은 섹션을 만든 뒤 이 순서로 한 번 정렬합니다.
 *
 * v1.2.0: 기기 색인 섹션을 모두 보여 준 뒤, **네이버 지도 → 네이버 증권 → 네이버 쇼핑** 을
 * 맨 아래에 덧붙입니다.
 *
 * 순수 목록이라 단위 테스트로 그대로 확인합니다.
 */
object SectionOrder {

    val ORDER: List<String> = listOf(
        Kind.PHONE_SECTION, // 전화·문자
        Kind.APP,           // 앱
        Kind.CONTACT,       // 연락처
        Kind.NOTION,        // 노션
        Kind.DRIVE,         // 드라이브
        Kind.BOOKMARK,      // 북마크
        Kind.FILE,          // 파일
        Kind.SMS,           // 문자
        Kind.CALL,          // 통화기록
        Kind.NAVER_MAP,     // 네이버 지도
        Kind.NAVER_STOCK,   // 네이버 증권
        Kind.NAVER_SHOP     // 네이버 쇼핑
    )

    /** 순서표에 없는 종류는 맨 뒤로 보냅니다. */
    fun indexOf(kind: String): Int {
        val index = ORDER.indexOf(kind)
        return if (index < 0) ORDER.size else index
    }

    /** 섹션 목록을 제자리에서 정렬합니다(안정 정렬). */
    fun sort(sections: MutableList<Section>) {
        if (sections.size < 2) return
        sections.sortBy { indexOf(it.kind) }
    }
}
