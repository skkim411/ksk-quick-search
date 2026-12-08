import java.io.File

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.ksk.quicksearch"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.ksk.quicksearch"
        minSdk = 26
        targetSdk = 34
        versionCode = 27
        versionName = "1.2.19"
        vectorDrawables { useSupportLibrary = true }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
        // v1.2.6: Compose 화면을 실제로 그려 PNG로 남기는 확인용 테스트를 돌리기 위한 설정입니다.
        // 이 작업 환경에서는 JVM의 user.home 이 '?' 로 잡혀 Robolectric 내려받기 폴더를 만들지 못합니다.
        System.getenv("HOME")?.let { home ->
            unitTests.all { it.systemProperty("user.home", home) }
        }
        val homeDir = System.getenv("HOME") ?: System.getProperty("java.io.tmpdir") ?: "."
        val testTmp = File(
            System.getenv("ROBOLECTRIC_TMP") ?: "$homeDir/ksk-quick-search-test-tmp"
        ).apply { mkdirs() }
        unitTests.all {
            it.systemProperty("java.io.tmpdir", testTmp.absolutePath)
        }
        val robolectricDeps = System.getenv("ROBOLECTRIC_DEPS") ?: "/workspace/toolchain/robolectric-deps"
        val runtimeJar = File(
            robolectricDeps,
            "android-all-instrumented-13-robolectric-9030017-i6.jar"
        )
        if (runtimeJar.isFile) {
            unitTests.all {
                it.systemProperty("robolectric.offline", "true")
                it.systemProperty("robolectric.dependency.dir", robolectricDeps)
            }
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")

    implementation(platform("androidx.compose:compose-bom:2024.09.02"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")

    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    debugImplementation("androidx.compose.ui:ui-tooling")

    // v1.1.5: 순수 로직(연락처 색인 변환 · 이름순 정렬) JVM 단위 테스트
    // v1.2.1: 검색 버튼 바가 만드는 구글·네이버 주소 인코딩 테스트
    // v1.2.2: 세로 버튼 줄의 4개+`···` 접기/펼치기 규칙 테스트
    // v1.2.3: 10개 기준 · 여울/솔이 버튼 · 검색 가능 앱 스캔(중복 제외·딥링크 URL·저장 형식) 테스트
    // v1.2.4: 레일 순서 유지 · 빈 공간 추가/이동/삭제 · 국가법령정보 주소 · Pickle 대기열 테스트
    testImplementation("junit:junit:4.13.2")

    // v1.2.6: 소제목·결과 행 실제 렌더 확인(로컬 JVM · Robolectric)
    testImplementation(platform("androidx.compose:compose-bom:2024.09.02"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("org.robolectric:robolectric:4.12.2")
    testImplementation("androidx.test:core:1.6.1")
}
