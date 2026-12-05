// 최상위 빌드 파일 — 플러그인 버전만 선언하고 하위 모듈에서 적용합니다.
plugins {
    id("com.android.application") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
}
