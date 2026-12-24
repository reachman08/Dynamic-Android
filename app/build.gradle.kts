plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.jihoon.dynamicisland"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.jihoon.dynamicisland"
        minSdk = 33
        targetSdk = 35
        versionCode = 17
        versionName = "1.3.12"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    // 안드로이드 기본 API 만 사용합니다. (추가 라이브러리 없음)
    // v1.3.5: 순수 Kotlin 영상 앱 분류기·정책 JVM 단위 테스트
    testImplementation("junit:junit:4.13.2")
}
