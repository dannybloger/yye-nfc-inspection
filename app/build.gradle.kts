plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// 版本號：每次發新版，versionCode +1
val appVersionCode = 1
val appVersionName = "1.0.0"

// 簽章資料由 GitHub Actions 的 Secrets 提供（見 README）
val keystorePath: String? = System.getenv("YYE_KEYSTORE_PATH")
// 可選：預設伺服器網址（GitHub Secret APPS_SCRIPT_URL），沒有就在 App 第一次開啟時輸入
val defaultServerUrl: String = System.getenv("APPS_SCRIPT_URL") ?: ""

android {
    namespace = "com.yye.inspection"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.yye.inspection"
        minSdk = 26
        targetSdk = 34
        versionCode = appVersionCode
        versionName = appVersionName
        buildConfigField("String", "DEFAULT_SERVER_URL", "\"$defaultServerUrl\"")
    }

    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("YYE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("YYE_KEY_ALIAS")
                keyPassword = System.getenv("YYE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (keystorePath != null) signingConfig = signingConfigs.getByName("release")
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
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}
