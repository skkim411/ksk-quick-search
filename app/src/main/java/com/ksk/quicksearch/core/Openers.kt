package com.ksk.quicksearch.core

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

object Openers {

    fun dial(context: Context, number: String): Boolean {
        val cleaned = number.replace(Regex("[^0-9+]"), "")
        if (cleaned.isEmpty()) {
            toast(context, "전화번호가 없습니다")
            return false
        }
        return start(context, Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleaned")))
    }

    fun sms(context: Context, number: String): Boolean {
        val cleaned = number.replace(Regex("[^0-9+]"), "")
        if (cleaned.isEmpty()) {
            toast(context, "번호가 없습니다")
            return false
        }
        return start(context, Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$cleaned")))
    }

    /**
     * 연락처 앱의 **해당 연락처 상세 화면**을 엽니다(연락처 카드를 눌렀을 때).
     *
     * 색인의 sourceKey는 `contact:<contactId>:<숫자만>` 형태라 가운데 숫자를 뽑아
     * `content://com.android.contacts/contacts/<id>`를 ACTION_VIEW로 엽니다.
     * 연락처 앱이 없거나 열지 못하면 전화 걸기([dial])로 넘어갑니다.
     */
    fun contact(context: Context, sourceKey: String, number: String): Boolean {
        val contactId = contactIdOf(sourceKey)
        if (contactId != null) {
            val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_URI, contactId)
            if (tryStart(context, Intent(Intent.ACTION_VIEW, uri))) return true
        }
        return dial(context, number)
    }

    /** `contact:4821:01012345678` → "4821". 연락처 id로 쓸 수 있는 숫자가 없으면 null. */
    fun contactIdOf(sourceKey: String): String? {
        val value = sourceKey.trim()
        val parts = value.split(':')
        val candidate = if (parts.size >= 2 && parts[0] == "contact") parts[1].trim() else value
        return if (candidate.isNotEmpty() && candidate.all { it.isDigit() }) candidate else null
    }

    /**
     * 설치 앱 실행 (v1.1.5). 앱 색인의 `ref` 는 패키지 이름입니다.
     * 홈에서도 바로 뜨도록 런처 인텐트를 그대로 씁니다.
     */
    fun app(context: Context, packageName: String): Boolean {
        val pkg = packageName.trim()
        if (pkg.isEmpty()) {
            toast(context, "앱 정보가 없습니다")
            return false
        }
        val launcher = try {
            context.packageManager.getLaunchIntentForPackage(pkg)
        } catch (t: Throwable) {
            null
        }
        if (launcher == null) {
            toast(context, "앱을 열 수 없습니다(삭제되었을 수 있습니다)")
            return false
        }
        return start(context, launcher)
    }

    fun url(context: Context, link: String): Boolean {
        if (link.isBlank()) return false
        return start(context, Intent(Intent.ACTION_VIEW, Uri.parse(link)))
    }

    /**
     * 카카오톡으로 연결합니다.
     *
     *  ① 연락처에 카톡 연동 행이 있으면(`kakaoDataUri`) 그 채팅방을 바로 엽니다.
     *  ② 연동이 없거나 열지 못하면 이름(없으면 번호)을 클립보드에 복사해 두고 카카오톡을 실행합니다.
     *     카톡 친구 검색창에 붙여넣으면 바로 찾을 수 있습니다.
     *     v1.1.3부터는 접근성 서비스(KakaoAssistService)를 켜 두면 이 이름이 검색창에 자동으로 들어갑니다.
     */
    fun kakao(context: Context, name: String, number: String, kakaoDataUri: String): Boolean {
        val target = kakaoUriOrNull(kakaoDataUri)
        if (target != null && tryStart(context, Intent(Intent.ACTION_VIEW, Uri.parse(target)))) {
            return true
        }
        val launcher = try {
            context.packageManager.getLaunchIntentForPackage(KAKAO_PACKAGE)
        } catch (t: Throwable) {
            null
        }
        if (launcher == null) {
            toast(context, "카카오톡이 설치되어 있지 않습니다")
            return false
        }
        val label = name.trim().ifEmpty { number.trim() }
        if (label.isNotEmpty()) {
            copyToClipboard(context, label)
            // v1.1.3: 접근성 서비스가 켜져 있으면 카톡 검색창에 이 이름을 자동으로 넣어 줍니다.
            // 15초가 지나면 저절로 사라지므로, 평소에 카톡을 열 때는 아무 일도 일어나지 않습니다.
            KakaoPendingSearch.setPending(label)
            toast(context, "'$label' 복사됨 · 카톡에서 붙여넣으세요")
        }
        return start(context, launcher)
    }

    /**
     * 색인에 담긴 카톡 연동 값이 실제 data URI인지 확인합니다.
     * v1.1.1까지는 연락처 `extra`에 contactId를 넣어 두었으므로, 그 값이 그대로 남아 있어도
     * 엉뚱한 URI를 열려고 하지 않고 복사·붙여넣기 경로로 넘어가게 합니다.
     */
    fun kakaoUriOrNull(raw: String): String? {
        val value = raw.trim()
        return if (value.startsWith("content://")) value else null
    }

    /**
     * 입력한 검색어를 구글에서 찾습니다.
     * 크롬(`com.android.chrome`)으로 먼저 열고, 크롬이 없거나 열지 못하면
     * 기본 브라우저로 넘어갑니다.
     */
    fun googleSearch(context: Context, query: String): Boolean {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            toast(context, "검색어가 없습니다")
            return false
        }
        val uri = Uri.parse(SearchLinks.google(trimmed))
        val chrome = Intent(Intent.ACTION_VIEW, uri).setPackage(CHROME_PACKAGE)
        if (tryStart(context, chrome)) return true
        if (tryStart(context, Intent(Intent.ACTION_VIEW, uri))) return true
        toast(context, "브라우저를 열 수 없습니다")
        return false
    }

    /**
     * 네이버 지도 앱에서 검색어를 찾습니다.
     *
     * `nmap://search?query=...` 로 지도 앱을 먼저 부르고, 지도 앱이 없거나 받지 않으면
     * 네이버 지도 웹(map.naver.com)으로 넘어갑니다.
     */
    fun naverMap(context: Context, query: String): Boolean {
        val text = query.trim()
        if (text.isEmpty()) {
            toast(context, "검색어가 없습니다")
            return false
        }
        if (tryStart(context, Intent(Intent.ACTION_VIEW, Uri.parse(SearchLinks.naverMapApp(text, context.packageName))))) {
            return true
        }
        if (tryStart(context, Intent(Intent.ACTION_VIEW, Uri.parse(SearchLinks.naverMapWeb(text))))) return true
        toast(context, "지도를 열 수 없습니다")
        return false
    }

    /** 네이버 앱 안 브라우저로 증권 검색을 엽니다(앱이 없으면 기본 브라우저). */
    fun naverStock(context: Context, query: String): Boolean =
        naverInApp(context, query, SearchLinks.naverStockApp(query), SearchLinks.naverStockWeb(query), "증권")

    /** 네이버 앱 안 브라우저로 쇼핑 검색을 엽니다(앱이 없으면 기본 브라우저). */
    fun naverShop(context: Context, query: String): Boolean =
        naverInApp(context, query, SearchLinks.naverShopApp(query), SearchLinks.naverShopWeb(query), "쇼핑")

    /** 네이버 앱 딥링크를 먼저 시도하고, 실패하면 같은 내용의 웹 주소를 엽니다. */
    private fun naverInApp(
        context: Context,
        query: String,
        appLink: String,
        webUrl: String,
        label: String
    ): Boolean {
        if (query.trim().isEmpty()) {
            toast(context, "검색어가 없습니다")
            return false
        }
        if (tryStart(context, Intent(Intent.ACTION_VIEW, Uri.parse(appLink)))) return true
        if (tryStart(context, Intent(Intent.ACTION_VIEW, Uri.parse(webUrl)))) return true
        toast(context, "네이버 $label 을(를) 열 수 없습니다")
        return false
    }

    /**
     * 파일 열기. MediaStore에서 온 항목은 content:// 로, 직접 스캔한 항목은 FileProvider로 엽니다.
     */
    fun file(context: Context, path: String, contentUri: String, name: String): Boolean {
        val mime = resolveMime(name)
        val uri: Uri = try {
            if (contentUri.isNotBlank()) {
                Uri.parse(contentUri)
            } else {
                val file = File(path)
                if (!file.exists()) {
                    toast(context, "파일을 찾을 수 없습니다")
                    return false
                }
                FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
            }
        } catch (t: Throwable) {
            toast(context, "파일을 열 수 없습니다")
            return false
        }
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return start(context, intent)
    }

    fun resolveMime(name: String): String {
        val extension = name.substringAfterLast('.', "").lowercase()
        if (extension.isEmpty()) return "*/*"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "*/*"
    }

    private fun start(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: ActivityNotFoundException) {
            toast(context, "이 항목을 열 수 있는 앱이 없습니다")
            false
        } catch (t: Throwable) {
            toast(context, "열 수 없습니다")
            false
        }
    }

    /** 안내 문구 없이 실행만 시도합니다(대체 앱으로 넘어갈 때 씀). */
    private fun tryStart(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: ActivityNotFoundException) {
            false
        } catch (t: Throwable) {
            false
        }
    }

    private const val CHROME_PACKAGE = "com.android.chrome"
    private const val KAKAO_PACKAGE = "com.kakao.talk"

    private fun copyToClipboard(context: Context, text: String) {
        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
            clipboard.setPrimaryClip(ClipData.newPlainText("퀵서치", text))
        } catch (t: Throwable) {
            // 복사가 실패해도 카톡은 그대로 열립니다.
        }
    }

    private fun toast(context: Context, message: String) {
        Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show()
    }
}
