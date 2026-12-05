package com.ksk.quicksearch.core

/** 검색 결과의 종류. DB의 kind 컬럼 값과 그대로 대응합니다. */
object Kind {
    const val NOTION = "notion"
    const val DRIVE = "drive"
    const val FILE = "file"
    const val CONTACT = "contact"
    const val SMS = "sms"
    const val CALL = "call"
    const val PHONE_SECTION = "phone"
    const val DEVICE = "device"

    fun label(kind: String): String = when (kind) {
        NOTION -> "노션"
        DRIVE -> "드라이브"
        FILE -> "파일"
        CONTACT -> "연락처"
        SMS -> "문자"
        CALL -> "통화기록"
        PHONE_SECTION -> "전화·문자"
        DEVICE -> "기기"
        else -> kind
    }

    fun mark(kind: String): String = when (kind) {
        NOTION -> "노"
        DRIVE -> "드"
        FILE -> "파"
        CONTACT -> "연"
        SMS -> "문"
        CALL -> "통"
        PHONE_SECTION -> "전"
        else -> "·"
    }
}
