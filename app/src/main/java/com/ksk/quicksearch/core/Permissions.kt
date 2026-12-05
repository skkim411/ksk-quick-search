package com.ksk.quicksearch.core

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.ksk.quicksearch.access.KakaoAssistService

object Permissions {

    /** 한 번에 요청하는 런타임 권한 (연락처 · 통화기록 · 문자) */
    val runtime: Array<String> = arrayOf(
        Manifest.permission.READ_CONTACTS,
        Manifest.permission.READ_CALL_LOG,
        Manifest.permission.READ_SMS
    )

    fun has(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun hasAllFilesAccess(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return Environment.isExternalStorageManager()
        }
        return has(context, Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun hasDeviceAccess(context: Context): Boolean = runtime.all { has(context, it) }

    fun missingRuntime(context: Context): List<String> = runtime.filter { !has(context, it) }

    /** "모든 파일 접근" 설정 화면으로 이동. 제조사별로 화면이 다를 수 있어 두 번 시도합니다. */
    fun openAllFilesSettings(context: Context) {
        val appIntent = Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:" + context.packageName)
        )
        val fallback = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
        if (startSafely(context, appIntent)) return
        if (startSafely(context, fallback)) return
        openAppSettings(context)
    }

    fun openAppSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:" + context.packageName)
        )
        startSafely(context, intent)
    }

    /**
     * 카톡 자동 입력 접근성 서비스([KakaoAssistService])가 켜져 있는지 확인합니다.
     * 설정의 접근성 서비스 목록(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)에
     * 이 앱의 서비스가 올라와 있으면 켜진 것으로 봅니다.
     */
    fun hasKakaoAssistAccess(context: Context): Boolean {
        val enabled = try {
            Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            )
        } catch (t: Throwable) {
            null
        }.orEmpty()
        if (enabled.isEmpty()) return false
        val component = ComponentName(context, KakaoAssistService::class.java)
        val flat = component.flattenToString()
        return enabled.split(':').any { entry ->
            entry.equals(flat, true) || entry.endsWith("/" + component.className, true)
        }
    }

    /** 접근성 설정 화면을 엽니다(제조사별로 다를 수 있어 앱 정보로 대신 넘어가기도 합니다). */
    fun openAccessibilitySettings(context: Context) {
        if (startSafely(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))) return
        openAppSettings(context)
    }

    private fun startSafely(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (t: Throwable) {
            false
        }
    }
}
