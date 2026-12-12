package com.ksk.quicksearch.net

import android.app.Application
import com.ksk.quicksearch.core.GoogleTasks
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections

/**
 * v1.2.23: Google Apps Script 웹앱의 `302 Found` 리다이렉트를 앱이 안전하게 따라가는지 확인합니다.
 *
 * GAS 는 `doPost` 결과를 바로 주지 않고 `script.googleusercontent.com` 주소로 302 를 돌려줍니다.
 * 그래서 이 테스트는 **로컬에 가짜 GAS 서버**(127.0.0.1 의 임의 포트, 직접 만든 최소 HTTP 서버)를 띄워:
 *  - 302 뒤에 **GET** 으로 넘어가 그 응답의 JSON 을 읽는지,
 *  - 307 은 **POST 와 본문을 그대로** 다시 보내는지,
 *  - Location 이 없으면 조용히 성공하지 않고 IOException 으로 실패하는지
 * 를 실제 소켓으로 확인합니다(외부 인터넷은 쓰지 않음).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class HttpJsonRedirectTest {

    private lateinit var server: FakeGasServer

    @Before
    fun startServer() {
        server = FakeGasServer().also { it.start() }
    }

    @After
    fun stopServer() {
        server.stop()
    }

    private fun base(): String = "http://127.0.0.1:" + server.port

    // ---------------------------------------------------------------- 리다이렉트 규칙(순수 함수)

    @Test
    fun `302 와 303 은 GET 으로 307 과 308 은 메서드를 유지한다`() {
        assertEquals("GET", HttpJson.methodAfterRedirect(302, "POST"))
        assertEquals("GET", HttpJson.methodAfterRedirect(303, "POST"))
        assertEquals("GET", HttpJson.methodAfterRedirect(301, "POST"))
        assertEquals("POST", HttpJson.methodAfterRedirect(307, "POST"))
        assertEquals("POST", HttpJson.methodAfterRedirect(308, "POST"))
        assertTrue(HttpJson.isRedirect(302))
        assertTrue(HttpJson.isRedirect(307))
        assertTrue(!HttpJson.isRedirect(200))
    }

    @Test
    fun `Location 이 상대 주소여도 현재 주소 기준으로 푼다`() {
        assertEquals(
            "https://script.google.com/macros/echo?x=1",
            HttpJson.resolveLocation("https://script.google.com/macros/s/AKfy/exec", "/macros/echo?x=1")
        )
        assertEquals(
            "https://script.googleusercontent.com/a/b",
            HttpJson.resolveLocation("https://script.google.com/macros/s/AKfy/exec", "https://script.googleusercontent.com/a/b")
        )
        assertNull(HttpJson.resolveLocation("https://script.google.com/x", "   "))
    }

    // ---------------------------------------------------------------- 실제 302 POST → GET

    @Test
    fun `GAS 의 302 를 따라가 GET 응답의 JSON 을 읽는다`() {
        val body = GoogleTasks.payload("수도요금 납부", "ksk-key")
        val response = HttpJson.postJsonFollow(
            base() + "/exec",
            GoogleTasks.headers("ksk-key") + mapOf("Content-Type" to GoogleTasks.CONTENT_TYPE),
            body
        )
        assertEquals("POST 로 보낸 뒤 GET 으로 결과를 가져옵니다", listOf("POST /exec", "GET /result"), server.calls)
        assertTrue("POST 본문에 제목이 들어 있어야 합니다: " + server.lastBody, server.lastBody.contains("수도요금 납부"))
        assertEquals("Bearer ksk-key", server.lastAuth)
        val result = GoogleTasks.parseResponse(response)
        assertTrue(result.ok)
        assertEquals("T-1", result.taskId)
    }

    @Test
    fun `307 은 POST 와 본문을 그대로 다시 보낸다`() {
        val response = HttpJson.postJsonFollow(
            base() + "/exec307",
            mapOf("Content-Type" to GoogleTasks.CONTENT_TYPE),
            GoogleTasks.payload("장보기", "")
        )
        assertEquals(listOf("POST /exec307", "POST /result307"), server.calls)
        assertEquals("result307 도 POST 로 받아야 합니다", "POST", response.getString("method"))
        assertTrue(response.getString("body").contains("장보기"))
    }

    @Test(expected = IOException::class)
    fun `Location 이 없는 302 는 성공으로 넘기지 않는다`() {
        HttpJson.postJsonFollow(base() + "/noloc", emptyMap(), GoogleTasks.payload("실패", ""))
    }

    // ---------------------------------------------------------------- 클라이언트 전체 흐름

    @Test
    fun `구글 할 일 클라이언트는 GAS 302 를 따라가 성공 결과를 돌려준다`() {
        val result = GoogleTasksClient.addTask(base() + "/exec", "ksk-key", "  수도요금 납부  ")
        assertTrue(result.message, result.ok)
        assertEquals(GoogleTasks.SUCCESS, result.message)
        assertEquals(listOf("POST /exec", "GET /result"), server.calls)
        assertTrue(server.lastBody.contains("\"title\":\"수도요금 납부\""))
        assertTrue(server.lastBody.contains("\"key\":\"ksk-key\""))
        assertTrue("token 은 보내지 않습니다", !server.lastBody.contains("\"token\""))
    }

    /**
     * GAS 흉내를 내는 **최소 HTTP 서버**. 외부 라이브러리 없이 소켓으로 요청 한 건씩 받아 응답합니다.
     *  - `/exec`     : POST → 302 Location: /result
     *  - `/result`   : 200 {"ok":true,"id":"T-1","title":"수도요금 납부"}
     *  - `/exec307`  : POST → 307 Location: /result307
     *  - `/result307`: 200 {"ok":true,"method":"...","body":"..."}
     *  - `/noloc`    : 302 (Location 없음)
     */
    private class FakeGasServer {
        private val socket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val port: Int get() = socket.localPort
        val calls: MutableList<String> = Collections.synchronizedList(mutableListOf())
        @Volatile var lastBody: String = ""
        @Volatile var lastAuth: String = ""
        private var thread: Thread? = null

        fun start() {
            thread = Thread {
                while (!socket.isClosed) {
                    val client = try {
                        socket.accept()
                    } catch (t: Throwable) {
                        break
                    }
                    runCatching { client.use { handle(it) } }
                }
            }.apply { isDaemon = true; start() }
        }

        fun stop() {
            runCatching { socket.close() }
            thread?.interrupt()
        }

        private fun handle(client: Socket) {
            val input = client.getInputStream()
            val output = client.getOutputStream()
            val head = readHead(input)
            val lines = head.split("\r\n")
            if (lines.isEmpty() || lines[0].isBlank()) return
            val parts = lines[0].split(" ")
            val method = parts[0]
            val path = parts.getOrNull(1)?.substringBefore('?').orEmpty()
            calls.add(method + " " + path)
            var contentLength = 0
            var auth = ""
            for (line in lines.drop(1)) {
                val colon = line.indexOf(':')
                if (colon <= 0) continue
                val name = line.substring(0, colon).trim().lowercase()
                val value = line.substring(colon + 1).trim()
                if (name == "content-length") contentLength = value.toIntOrNull() ?: 0
                if (name == "authorization") auth = value
            }
            val body = readFully(input, contentLength)
            if (method == "POST") lastBody = body
            lastAuth = auth.ifEmpty { lastAuth }
            when (path) {
                "/exec" -> send(output, "302 Found", mapOf("Location" to "/result"), "")
                "/result" -> send(output, "200 OK", emptyMap(), """{"ok":true,"id":"T-1","title":"수도요금 납부"}""")
                "/exec307" -> send(output, "307 Temporary Redirect", mapOf("Location" to "/result307"), "")
                "/result307" -> send(
                    output,
                    "200 OK",
                    emptyMap(),
                    """{"ok":true,"method":""" + JSONObject.quote(method) + """,""" +
                        """"body":""" + JSONObject.quote(body) + "}"
                )
                "/noloc" -> send(output, "302 Found", emptyMap(), "")
                else -> send(output, "404 Not Found", emptyMap(), "")
            }
        }

        private fun readHead(input: InputStream): String {
            val out = StringBuilder()
            var state = 0
            while (true) {
                val b = input.read()
                if (b < 0) break
                out.append(b.toChar())
                state = when {
                    (state == 0 || state == 2) && b == '\r'.code -> state + 1
                    (state == 1 || state == 3) && b == '\n'.code -> state + 1
                    else -> if (b == '\r'.code) 1 else 0
                }
                if (state == 4) break
            }
            return out.toString()
        }

        private fun readFully(input: InputStream, length: Int): String {
            if (length <= 0) return ""
            val bytes = ByteArray(length)
            var read = 0
            while (read < length) {
                val n = input.read(bytes, read, length - read)
                if (n <= 0) break
                read += n
            }
            return String(bytes, 0, read, Charsets.UTF_8)
        }

        private fun send(
            output: java.io.OutputStream,
            status: String,
            headers: Map<String, String>,
            body: String
        ) {
            val bytes = body.toByteArray(Charsets.UTF_8)
            val head = StringBuilder("HTTP/1.1 " + status + "\r\n")
            head.append("Content-Length: ").append(bytes.size).append("\r\n")
            head.append("Content-Type: application/json; charset=utf-8\r\n")
            headers.forEach { (k, v) -> head.append(k).append(": ").append(v).append("\r\n") }
            head.append("Connection: close\r\n\r\n")
            output.write(head.toString().toByteArray(Charsets.UTF_8))
            if (bytes.isNotEmpty()) output.write(bytes)
            output.flush()
        }
    }
}
