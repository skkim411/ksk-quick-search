package com.ksk.quicksearch.sync

import android.content.Context
import com.ksk.quicksearch.core.Formatters
import com.ksk.quicksearch.core.Kind
import com.ksk.quicksearch.core.Permissions
import com.ksk.quicksearch.core.Prefs
import com.ksk.quicksearch.data.HitSeed
import com.ksk.quicksearch.data.SearchDatabase
import com.ksk.quicksearch.data.SyncResult
import com.ksk.quicksearch.index.DeviceIndexer
import com.ksk.quicksearch.index.FileIndexer
import com.ksk.quicksearch.net.DriveClient
import com.ksk.quicksearch.net.GoogleAuth
import com.ksk.quicksearch.net.NotionClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 각 소스를 읽어 로컬 FTS 색인을 갱신합니다.
 * WorkManager(주기 동기화)와 설정 화면(즉시 동기화) 양쪽에서 같은 함수를 씁니다.
 */
object SyncEngine {

    /** v1.1.2: 연락처 카톡 연동 URI가 색인에 들어갔는지 표시하는 meta 키. */
    private const val META_KAKAO_LINKS = "device.kakao.links"

    private fun db(context: Context): SearchDatabase = SearchDatabase.get(context)

    suspend fun runDevice(context: Context): SyncResult = withContext(Dispatchers.IO) {
        val database = db(context)
        if (!Permissions.hasDeviceAccess(context)) {
            return@withContext SyncResult(Kind.DEVICE, false, 0, "연락처·통화기록·문자 권한이 필요합니다")
        }
        try {
            val counts = DeviceIndexer.indexAll(context, database)
            val now = System.currentTimeMillis()
            database.putMeta("sync.device.last", now.toString())
            database.putMeta("count.contact", counts.contacts.toString())
            database.putMeta("count.call", counts.calls.toString())
            database.putMeta("count.sms", counts.sms.toString())
            database.putMeta(META_KAKAO_LINKS, "1")
            SyncResult(
                Kind.DEVICE, true, counts.total,
                "연락처 ${Formatters.count(counts.contacts)} · 통화 ${Formatters.count(counts.calls)} · 문자 ${Formatters.count(counts.sms)}"
            )
        } catch (t: Throwable) {
            database.putMeta("error.device", t.message ?: t.javaClass.simpleName)
            SyncResult(Kind.DEVICE, false, 0, t.message ?: "기기 색인 실패")
        }
    }

    /**
     * v1.1.1까지의 색인은 연락처 `extra`에 contactId만 담고 있어 카톡 채팅방을 바로 열 수 없습니다.
     * 앱을 열었을 때 이 표시가 없으면 기기 색인을 **한 번만** 다시 돌려 카톡 연동 URI를 채웁니다.
     * @return 다시 색인했으면 true
     */
    suspend fun ensureKakaoLinks(context: Context): Boolean = withContext(Dispatchers.IO) {
        val database = db(context)
        if (database.getMeta(META_KAKAO_LINKS) == "1") return@withContext false
        if (!Permissions.hasDeviceAccess(context)) return@withContext false
        runDevice(context).ok
    }

    suspend fun runFiles(context: Context): SyncResult = withContext(Dispatchers.IO) {
        val database = db(context)
        if (!Permissions.hasAllFilesAccess(context)) {
            return@withContext SyncResult(Kind.FILE, false, 0, "모든 파일 접근 권한이 필요합니다")
        }
        try {
            val count = FileIndexer.index(context, database)
            if (count < 0) return@withContext SyncResult(Kind.FILE, false, 0, "모든 파일 접근 권한이 필요합니다")
            database.putMeta("sync.file.last", System.currentTimeMillis().toString())
            SyncResult(Kind.FILE, true, count, "파일 ${Formatters.count(count)}건 색인")
        } catch (t: Throwable) {
            database.putMeta("error.file", t.message ?: t.javaClass.simpleName)
            SyncResult(Kind.FILE, false, 0, t.message ?: "파일 색인 실패")
        }
    }

    suspend fun runNotion(context: Context): SyncResult = withContext(Dispatchers.IO) {
        val database = db(context)
        val token = Prefs.settings(context).notionToken.trim()
        if (token.isEmpty()) {
            return@withContext SyncResult(Kind.NOTION, false, 0, "노션 Integration Token을 먼저 입력하세요")
        }
        try {
            val pages = NotionClient(token).listPages()
            val seeds = pages.asSequence().map { page ->
                HitSeed(
                    sourceKey = "notion:${page.id}",
                    title = page.title,
                    subtitle = "노션 페이지",
                    body = page.title,
                    ref = page.url,
                    extra = page.id,
                    modified = page.editedAt
                )
            }
            val count = database.replaceKind(Kind.NOTION, seeds)
            database.putMeta("sync.notion.last", System.currentTimeMillis().toString())
            database.putMeta("error.notion", "")
            SyncResult(Kind.NOTION, true, count, "노션 페이지 ${Formatters.count(count)}건 동기화")
        } catch (t: Throwable) {
            val message = t.message ?: "노션 동기화 실패"
            database.putMeta("error.notion", message)
            SyncResult(Kind.NOTION, false, 0, message)
        }
    }

    suspend fun runDrive(context: Context): SyncResult = withContext(Dispatchers.IO) {
        val database = db(context)
        val (token, error) = resolveDriveToken(context)
        if (token == null) {
            return@withContext SyncResult(Kind.DRIVE, false, 0, error ?: "드라이브 연동이 필요합니다")
        }
        try {
            val files = DriveClient(token).listFiles()
            val seeds = files.asSequence().map { file ->
                val label = Formatters.mimeLabel(file.mimeType)
                HitSeed(
                    sourceKey = "drive:${file.id}",
                    title = file.name,
                    subtitle = "드라이브 · $label",
                    body = file.name + " " + label,
                    ref = file.webViewLink,
                    extra = file.id,
                    modified = file.modifiedAt
                )
            }
            val count = database.replaceKind(Kind.DRIVE, seeds)
            database.putMeta("sync.drive.last", System.currentTimeMillis().toString())
            database.putMeta("error.drive", "")
            SyncResult(Kind.DRIVE, true, count, "드라이브 파일 ${Formatters.count(count)}건 동기화")
        } catch (t: Throwable) {
            val message = t.message ?: "드라이브 동기화 실패"
            database.putMeta("error.drive", message)
            SyncResult(Kind.DRIVE, false, 0, message)
        }
    }

    suspend fun runAll(context: Context): List<SyncResult> {
        val results = ArrayList<SyncResult>(4)
        results.add(runDevice(context))
        results.add(runFiles(context))
        results.add(runNotion(context))
        results.add(runDrive(context))
        return results
    }

    /** refresh_token이 있으면 access_token을 새로 발급받아 저장합니다. */
    private suspend fun resolveDriveToken(context: Context): Pair<String?, String?> {
        val settings = Prefs.settings(context)
        val canRefresh = settings.driveRefreshToken.isNotBlank() && settings.driveClientId.isNotBlank()
        if (canRefresh) {
            try {
                val token = GoogleAuth.refreshAccessToken(
                    settings.driveClientId,
                    settings.driveClientSecret,
                    settings.driveRefreshToken
                )
                Prefs.setDriveAccessToken(context, token)
                return token to null
            } catch (t: Throwable) {
                if (settings.driveAccessToken.isNotBlank()) return settings.driveAccessToken to null
                return null to (t.message ?: "구글 토큰 갱신 실패")
            }
        }
        if (settings.driveAccessToken.isNotBlank()) return settings.driveAccessToken to null
        return null to "드라이브 토큰이 없습니다"
    }
}
