import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    kotlin("android")
}

val legacyAudio = providers.gradleProperty("legacyAudio").map { it.toBooleanStrict() }.getOrElse(false)
if (!legacyAudio) layout.buildDirectory.set(file("build/platform"))

val signingProperties =
    Properties().apply {
        val config = rootProject.file("keystore.properties")
        if (config.exists()) config.inputStream().use { load(it) }
    }

// 自用发行线：仓库坐标放在不入库的 update.properties 里；公开仓库匿名访问，令牌可留空。
val updateProperties =
    Properties().apply {
        val config = rootProject.file("update.properties")
        if (config.exists()) config.inputStream().use { load(it) }
    }

fun updateValue(env: String, key: String): String =
    (System.getenv(env) ?: updateProperties.getProperty(key) ?: "").trim()

fun signingValue(env: String, key: String): String? =
    System.getenv(env) ?: signingProperties.getProperty(key)

// 发行 ABI 白名单：默认只出电视盒子要用的 arm64-v8a / armeabi-v7a。
// 雷电9 等 x86_64 模拟器测试包用 -PtvAbis=x86_64 单独构建，不进正式发行包。
val tvAbis: List<String> =
    (providers.gradleProperty("tvAbis").getOrNull() ?: "arm64-v8a,armeabi-v7a")
        .split(",").map { it.trim() }.filter { it.isNotEmpty() }

// AGP 8.11 默认 NDK 与已装 NDK 不一致时会静默跳过 .so 符号剥离，
// 导致 release 包把 157MB/ABI 的未剥离 libflutter.so 原样打进去。
val ndkVersionPin: String =
    (System.getenv("HONGGUOTV_NDK_VERSION")
        ?: providers.gradleProperty("ndkVersion").getOrNull()
        ?: "28.2.13676358").trim()

android {
    namespace = "com.hongguotv.nativeapp"
    compileSdk = 36
    ndkVersion = ndkVersionPin
    defaultConfig {
        ndk { abiFilters += tvAbis }
        applicationId = "com.hongguotv.nativeapp"
        testInstrumentationRunner = "com.hongguotv.nativeapp.LivePlaybackInstrumentation"
        manifestPlaceholders["appLabel"] = "红果TV"
        minSdk = 21
        // 果幕 (com.guomu.huangguo) requires API 24, so the entry only ships on
        // platforms that can also install it.
        if (!legacyAudio) minSdk = 24
        buildConfigField("boolean", "LEGACY_AUDIO", legacyAudio.toString())
        buildConfigField("String", "UPDATE_REPO_OWNER", "\"${updateValue("HONGGUOTV_UPDATE_OWNER", "owner")}\"")
        buildConfigField("String", "UPDATE_REPO_NAME", "\"${updateValue("HONGGUOTV_UPDATE_REPO", "repo")}\"")
        buildConfigField("String", "UPDATE_REPO_TOKEN", "\"${updateValue("HONGGUOTV_UPDATE_TOKEN", "token")}\"")
        targetSdk = 36
        // Local delivery line: upstream update packages never replace this build.
        // 新仓独立版本段：0.1.01 起递增，versionCode 从 1000001 起，不与旧线 26xxxxxxx 混淆。
        versionCode = System.getenv("HONGGUOTV_VERSION_CODE")?.toInt() ?: 1000001
        versionName = System.getenv("HONGGUOTV_VERSION_NAME") ?: "0.1.01"
    }
    // The 果幕 switch build carries no native payload, so one APK is enough.
    splits {
        abi {
            isEnable = false
            reset()
            include("armeabi-v7a", "arm64-v8a")
            isUniversalApk = true
        }
    }
    buildFeatures { buildConfig = true }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            // API 21/22 cases run in the compatibility build; the platform APK cannot install there.
            if (!legacyAudio) it.systemProperty("robolectric.enabledSdks", (23..36).joinToString(","))
            it.systemProperty(
                "robolectric.dependency.repo.url",
                "https://repo.maven.apache.org/maven2",
            )
        }
    }
    signingConfigs {
        create("delivery") {
            storeFile = signingValue("HONGGUOTV_KEYSTORE", "storeFile")?.let { file(it) }
            storePassword = signingValue("HONGGUOTV_STORE_PASSWORD", "storePassword")
            keyAlias = signingValue("HONGGUOTV_KEY_ALIAS", "keyAlias")
            keyPassword = signingValue("HONGGUOTV_KEY_PASSWORD", "keyPassword")
        }
    }
    buildTypes {
        getByName("debug") {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug.20261114"
            manifestPlaceholders["appLabel"] = "红果TV"
        }
        create("profile") {
            initWith(getByName("debug"))
        }
        getByName("release") {
            signingConfig = signingConfigs.getByName("delivery")
            isMinifyEnabled = true
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    packaging { resources.excludes += setOf("META-INF/versions/**", "META-INF/*.kotlin_module") }
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("org.robolectric:robolectric:4.14.1") {
        // API 23 tests use legacy graphics, without the cross-platform native renderer.
        exclude(group = "org.robolectric", module = "nativeruntime-dist-compat")
    }
    implementation("androidx.core:core:1.8.0")
    // 宿主侧内嵌 i短剧 需要 ComponentActivity（提供 ViewTreeLifecycleOwner，ComposeView 才能挂进来）。
    implementation("androidx.activity:activity:1.9.3")
    implementation("com.google.zxing:core:3.5.3")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.5")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    if (legacyAudio) implementation(project(":decoder-ffmpeg"))
    implementation(project(":core")) { exclude(group = "org.json") }
    implementation(project(":feature-iduanju"))
    // 果幕 Flutter module AAR（按构建类型选用对应产物）。
    debugImplementation("com.guomu.huangguo:flutter_debug:1.0")
    add("profileImplementation", "com.guomu.huangguo:flutter_profile:1.0")
    releaseImplementation("com.guomu.huangguo:flutter_release:1.0")
    // Keep host aligned with the Media3 version already verified on the TV box.
    implementation("androidx.media3:media3-exoplayer:1.9.2")
    implementation("androidx.media3:media3-exoplayer-hls:1.9.2")
    implementation("androidx.media3:media3-ui:1.9.2")
}

