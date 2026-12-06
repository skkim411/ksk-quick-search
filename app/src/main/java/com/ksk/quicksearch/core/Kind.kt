package com.ksk.quicksearch.core

/** 검색 결과의 종류. DB의 kind 컬럼 값과 그대로 대응합니다. */
object Kind {
    /** v1.1.5: 기기에 설치된 앱(실행 아이콘) + 사용자 단축어 */
    const val APP = "app"
    const val NOTION = "notion"
    const val DRIVE = "drive"
    /** v1.1.4: 크롬 북마크(bookmarks.html) 색인 */
    const val BOOKMARK = "bookmark"
    const val FILE = "file"
    const val CONTACT = "contact"
    const val SMS = "sms"
    const val CALL = "call"
    const val PHONE_SECTION = "phone"
    const val DEVICE = "device"

    fun label(kind: String): String = when (kind) {
        APP -> "앱"
        NOTION -> "노션"
        DRIVE -> "드라이브"
        BOOKMARK -> "북마크"
        FILE -> "파일"
        CONTACT -> "연락처"
        SMS -> "문자"
        CALL -> "통화기록"
        PHONE_SECTION -> "전화·문자"
        DEVICE -> "기기"
        else -> kind
    }

    fun mark(kind: String): String = when (kind) {
        APP -> "앱"
        NOTION -> "노"
        DRIVE -> "드"
        BOOKMARK -> "북"
        FILE -> "파"
        CONTACT -> "연"
        SMS -> "문"
        CALL -> "통"
        PHONE_SECTION -> "전"
        else -> "·"
    }
}
