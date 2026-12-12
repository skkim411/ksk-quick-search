package com.ksk.quicksearch.net

import com.ksk.quicksearch.core.GoogleTasks

/**
 * v1.2.23: 검색어를 **구글 할 일(Google Tasks)** 에 등록하는 백그라운드 호출.
 *
 * 창을 바꾸지 않고 여울이 배포한 Google Apps Script 웹앱으로 HTTP POST 한 번을 보냅니다.
 * 요청·응답 규격은 [GoogleTasks] 한 곳에 모아 두었습니다(여울이 GAS 를 1:1로 맞추는 기준).
 * 네트워크 예외는 던지지 않고 [GoogleTasks.Result] 로 돌려줍니다(화면은 토스트만 띄움).
 */
object GoogleTasksClient {

    /**
     * @param url 설정에 저장한 GAS 웹앱 주소(`https://script.google.com/macros/s/.../exec`).
     * @param token 같은 스크립트에 넣은 인증 키. 비어 있으면 Bearer 헤더 없이 보냅니다.
     * @param title 검색창에 입력한 문구.
     */
    fun addTask(url: String, token: String, title: String): GoogleTasks.Result {
        val endpoint = GoogleTasks.normalizeUrl(url)
        if (endpoint.isEmpty()) return GoogleTasks.Result(false, GoogleTasks.NO_URL)
        val text = title.trim()
        if (text.isEmpty()) return GoogleTasks.Result(false, GoogleTasks.NO_QUERY)
        val body = GoogleTasks.payload(text, token)
        return try {
            val headers = GoogleTasks.headers(token) + mapOf("Content-Type" to GoogleTasks.CONTENT_TYPE)
            val response = HttpJson.postJsonFollow(endpoint, headers, body)
            GoogleTasks.parseResponse(response)
        } catch (t: Throwable) {
            GoogleTasks.Result(false, GoogleTasks.failureMessage(t))
        }
    }
}
