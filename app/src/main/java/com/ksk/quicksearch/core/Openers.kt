package com.ksk.quicksearch.core

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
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

    fun url(context: Context, link: String): Boolean {
        if (link.isBlank()) return false
        return start(context, Intent(Intent.ACTION_VIEW, Uri.parse(link)))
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
        val uri = Uri.parse("https://www.google.com/search?q=" + Uri.encode(trimmed))
        val chrome = Intent(Intent.ACTION_VIEW, uri).setPackage(CHROME_PACKAGE)
        if (tryStart(context, chrome)) return true
        if (tryStart(context, Intent(Intent.ACTION_VIEW, uri))) return true
        toast(context, "브라우저를 열 수 없습니다")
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

    private fun toast(context: Context, message: String) {
        Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show()
    }
}
