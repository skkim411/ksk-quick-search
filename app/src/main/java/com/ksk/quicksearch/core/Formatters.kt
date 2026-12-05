package com.ksk.quicksearch.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {

    fun count(value: Int): String = String.format(Locale.KOREA, "%,d", value)

    fun relativeTime(millis: Long, now: Long = System.currentTimeMillis()): String {
        if (millis <= 0L) return ""
        val diff = now - millis
        if (diff < 0L) return date(millis)
        val minutes = diff / 60_000L
        return when {
            minutes < 1L -> "방금"
            minutes < 60L -> "${minutes}분 전"
            minutes < 60L * 24L -> "${minutes / 60L}시간 전"
            minutes < 60L * 24L * 7L -> "${minutes / (60L * 24L)}일 전"
            else -> date(millis)
        }
    }

    fun date(millis: Long): String =
        SimpleDateFormat("yyyy.MM.dd", Locale.KOREA).format(Date(millis))

    fun dateTime(millis: Long): String =
        SimpleDateFormat("MM.dd HH:mm", Locale.KOREA).format(Date(millis))

    fun fileSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        if (bytes < 1024L) return "${bytes}B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.KOREA, "%.0fKB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.KOREA, "%.1fMB", mb)
        return String.format(Locale.KOREA, "%.2fGB", mb / 1024.0)
    }

    fun mimeLabel(mime: String): String = when {
        mime.startsWith("application/vnd.google-apps.folder") -> "드라이브 폴더"
        mime.startsWith("application/vnd.google-apps.document") -> "Google 문서"
        mime.startsWith("application/vnd.google-apps.spreadsheet") -> "Google 스프레드시트"
        mime.startsWith("application/vnd.google-apps.presentation") -> "Google 프레젠테이션"
        mime.startsWith("application/vnd.google-apps.form") -> "Google 설문지"
        mime.startsWith("application/vnd.google-apps") -> "Google 파일"
        mime == "application/pdf" -> "PDF"
        mime.startsWith("image/") -> "이미지"
        mime.startsWith("video/") -> "동영상"
        mime.startsWith("audio/") -> "오디오"
        mime.startsWith("text/") -> "텍스트"
        mime.contains("word") || mime.contains("hwp") -> "문서"
        mime.contains("sheet") || mime.contains("excel") -> "스프레드시트"
        mime.contains("presentation") || mime.contains("powerpoint") -> "프레젠테이션"
        mime.contains("zip") -> "압축파일"
        mime.isBlank() -> "파일"
        else -> "파일"
    }
}
