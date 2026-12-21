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
        versionCode = 2
        versionName = "1.1.0"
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
}
