plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// 版本号：CI 通过 -PversionName=2.0.0 注入（来自 Git Tag），本地默认使用下方值
val appVersionName: String = (project.findProperty("versionName") as String?)
    ?.removePrefix("v")
    ?.takeIf { it.isNotBlank() }
    ?: "2.0.0"

// versionCode = major * 10000 + minor * 100 + patch，保证随 Tag 单调递增
val appVersionCode: Int = appVersionName
    .substringBefore("-")
    .split(".")
    .map { it.toIntOrNull() ?: 0 }
    .let { parts -> (parts.getOrElse(0) { 0 } * 10000) + (parts.getOrElse(1) { 0 } * 100) + parts.getOrElse(2) { 0 } }
    .coerceAtLeast(1)

// Release 签名：从环境变量读取（GitHub Secrets），缺省时回退到 debug 签名
val releaseKeystorePath: String? = System.getenv("TING_KEYSTORE_FILE")?.takeIf { it.isNotBlank() }
val hasReleaseSigning: Boolean = releaseKeystorePath != null && file(releaseKeystorePath).exists()

android {
    namespace = "com.storybox.launcher"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.storybox.launcher"
        minSdk = 26
        targetSdk = 33
        versionCode = appVersionCode
        versionName = appVersionName
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseKeystorePath!!)
                storePassword = System.getenv("TING_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("TING_KEY_ALIAS")
                keyPassword = System.getenv("TING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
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
        viewBinding = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.activity:activity-ktx:1.8.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.cardview:cardview:1.0.0")
    implementation("androidx.media:media:1.7.0")

    // Media3 (ExoPlayer) + 边播边缓存
    implementation("androidx.media3:media3-exoplayer:1.2.1")
    implementation("androidx.media3:media3-datasource:1.2.1")
    implementation("androidx.media3:media3-datasource-okhttp:1.2.1")

    // 网络请求 + JSON + 协程
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
}
