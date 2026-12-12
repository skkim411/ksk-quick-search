package com.ksk.quicksearch.core

import android.app.Application
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * v1.2.23: 구글 할 일(GAS 웹앱) 요청·응답 규격을 확인합니다.
 *
 * 여울이 GAS 스크립트를 이 규격에 1:1로 맞출 수 있게, 앱이 실제로 보내는 JSON 키와
 * 응답 해석(성공·실패·옛 스크립트 호환)을 앱 없이 검증합니다.
 * org.json 구현을 실제로 쓰기 위해 Robolectric 으로 돌립니다(단, 화면·네트워크는 쓰지 않음).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class GoogleTasksTest {

    // ---------------------------------------------------------------- 주소

    @Test
    fun `웹앱 주소는 앞뒤 공백을 지우고 스킴이 없으면 https 를 붙인다`() {
        assertEquals(
            "https://script.google.com/macros/s/AKfy/exec",
            GoogleTasks.normalizeUrl("  https://script.google.com/macros/s/AKfy/exec  ")
        )
        assertEquals(
            "https://script.google.com/macros/s/AKfy/exec",
            GoogleTasks.normalizeUrl("script.google.com/macros/s/AKfy/exec")
        )
        assertEquals(
            "http://192.168.0.10:8080/exec",
            GoogleTasks.normalizeUrl("http://192.168.0.10:8080/exec")
        )
        assertEquals("빈 값은 빈 문자열", "", GoogleTasks.normalizeUrl("   "))
        assertEquals("주소가 아닌 값은 받지 않는다", "", GoogleTasks.normalizeUrl("script.google.com 아님"))
    }

    // ---------------------------------------------------------------- 요청 본문

    @Test
    fun `요청 본문은 key 와 title 둘만 담는다`() {
        val body = GoogleTasks.payload("  수도요금 납부  ", "  ksk-key  ")
        assertEquals("수도요금 납부", body.getString("title"))
        assertEquals("인증 키는 GAS 가 읽는 이름 key", "ksk-key", body.getString("key"))
        assertEquals("키는 이 둘뿐입니다(token 은 보내지 않음)", 2, body.length())
        assertTrue(body.has("key"))
        assertTrue(body.has("title"))
        assertTrue("token 이라는 이름은 쓰지 않습니다", !body.has("token"))
    }

    @Test
    fun `제목은 1024자까지만 보낸다`() {
        val long = "가".repeat(GoogleTasks.TITLE_MAX + 50)
        val body = GoogleTasks.payload(long, "k")
        assertEquals(GoogleTasks.TITLE_MAX, body.getString("title").length)
    }

    @Test
    fun `인증 키가 있으면 Bearer 헤더를 달고 없으면 달지 않는다`() {
        assertEquals("Bearer ksk-key", GoogleTasks.headers(" ksk-key ").get("Authorization"))
        assertTrue("키가 비면 헤더 없이 보냅니다(인증은 본문 key)", GoogleTasks.headers("   ").isEmpty())
        assertEquals("Content-Type 은 JSON", "application/json; charset=utf-8", GoogleTasks.CONTENT_TYPE)
        assertTrue(
            "기본 웹앱 주소는 여울이 배포한 GAS 웹앱입니다",
            GoogleTasks.DEFAULT_URL.startsWith("https://script.google.com/macros/s/")
        )
        assertTrue(GoogleTasks.DEFAULT_URL.endsWith("/exec"))
    }

    // ---------------------------------------------------------------- 응답 해석

    @Test
    fun `ok true 는 등록 성공으로 본다`() {
        val result = GoogleTasks.parseResponse(
            JSONObject("""{"ok":true,"id":"TASK-1","title":"수도요금 납부"}""")
        )
        assertTrue(result.ok)
        assertEquals("할 일에 등록했습니다", result.message)
        assertEquals("TASK-1", result.taskId)
        assertEquals("수도요금 납부", result.title)
    }

    @Test
    fun `ok false 는 error 코드를 알아보기 쉬운 문구로 바꿔 보여 준다`() {
        val denied = GoogleTasks.parseResponse(JSONObject("""{"ok":false,"error":"unauthorized"}"""))
        assertFalse(denied.ok)
        assertEquals("인증 키를 확인해 주세요", denied.message)

        val empty = GoogleTasks.parseResponse(JSONObject("""{"ok":false,"error":"empty_title"}"""))
        assertFalse(empty.ok)
        assertEquals("할 일 내용을 입력해 주세요", empty.message)

        val other = GoogleTasks.parseResponse(JSONObject("""{"ok":false,"error":"list_not_found"}"""))
        assertFalse(other.ok)
        assertEquals("모르는 코드는 코드 그대로", "list_not_found", other.message)
    }

    @Test
    fun `message 만 있는 실패 응답도 읽는다`() {
        val result = GoogleTasks.parseResponse(JSONObject("""{"ok":false,"message":"할 일 목록을 찾지 못했습니다"}"""))
        assertFalse(result.ok)
        assertEquals("할 일 목록을 찾지 못했습니다", result.message)
        assertEquals("이유가 없으면 기본 문구", GoogleTasks.DEFAULT_FAILURE, GoogleTasks.parseResponse(JSONObject("""{"ok":false}""")).message)
    }

    @Test
    fun `키가 비어 있으면 저장 기본값은 여울 웹앱이고 인증 키는 빈 값이다`() {
        val settings = AppSettings()
        assertEquals(GoogleTasks.DEFAULT_URL, settings.googleTasksUrl)
        assertEquals("", settings.googleTasksToken)
    }

    @Test
    fun `ok 가 없어도 id 나 title 이 있으면 성공, error 가 있으면 실패다`() {
        assertTrue(GoogleTasks.parseResponse(JSONObject("""{"id":"T-9"}""")).ok)
        assertTrue(GoogleTasks.parseResponse(JSONObject("""{"title":"장보기"}""")).ok)
        assertFalse(GoogleTasks.parseResponse(JSONObject("""{"error":"스크립트 오류"}""")).ok)
        // 본문이 비어 있어도 HTTP 2xx 면 성공(옛 스크립트 호환)
        assertTrue(GoogleTasks.parseResponse(JSONObject()).ok)
        assertTrue(GoogleTasks.parseResponseText("   ").ok)
    }

    @Test
    fun `JSON 이 아닌 응답은 공개 설정을 확인하라는 안내로 바꾼다`() {
        val result = GoogleTasks.parseResponseText("<html><body>로그인이 필요합니다</body></html>")
        assertFalse(result.ok)
        assertTrue("안내 문구: " + result.message, result.message.contains("모든 사용자"))
    }

    // ---------------------------------------------------------------- 실패 문구

    @Test
    fun `HTTP 오류는 짧은 한국어 안내로 바꾼다`() {
        val denied = GoogleTasks.failureMessage(java.io.IOException("HTTP 403: <html>forbidden</html>"))
        assertTrue(denied, denied.contains("HTTP 403"))
        assertTrue(denied, denied.contains("인증 키"))
        val broken = GoogleTasks.failureMessage(java.io.IOException("HTTP 500: boom"))
        assertTrue(broken, broken.contains("HTTP 500"))
        assertEquals("연결하지 못했습니다", GoogleTasks.failureMessage(java.io.IOException()))
        assertTrue(
            "긴 원문은 160자로 자릅니다",
            GoogleTasks.failureMessage(java.io.IOException("x".repeat(400))).length <= 160
        )
        assertEquals("할 일 등록 실패 · 이유", GoogleTasks.failureToast("이유"))
    }

    // ---------------------------------------------------------------- 클라이언트(네트워크 없이 거르는 부분)

    @Test
    fun `주소가 비어 있으면 아무것도 보내지 않고 설정 안내를 돌려준다`() {
        val result = com.ksk.quicksearch.net.GoogleTasksClient.addTask("   ", "k", "장보기")
        assertFalse(result.ok)
        assertEquals(GoogleTasks.NO_URL, result.message)
        assertTrue(result.message.contains("설정"))
    }
    @Test
    fun `검색어가 비어 있으면 보내지 않는다`() {
        val result = com.ksk.quicksearch.net.GoogleTasksClient.addTask(
            "https://script.google.com/macros/s/AKfy/exec", "k", "   "
        )
        assertFalse(result.ok)
        assertEquals(GoogleTasks.NO_QUERY, result.message)
    }
}
