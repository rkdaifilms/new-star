plugins { id("com.android.application"); id("org.jetbrains.kotlin.android"); id("org.jetbrains.kotlin.plugin.compose") }

val releaseStoreFile = providers.environmentVariable("ANDROID_KEYSTORE_FILE").orNull
val releaseStorePassword = providers.environmentVariable("ANDROID_KEYSTORE_PASSWORD").orNull
val releaseKeyAlias = providers.environmentVariable("ANDROID_KEY_ALIAS").orNull
val releaseKeyPassword = providers.environmentVariable("ANDROID_KEY_PASSWORD").orNull
val testStoreFile = providers.environmentVariable("ANDROID_TEST_KEYSTORE_FILE").orNull
val testStorePassword = providers.environmentVariable("ANDROID_TEST_KEYSTORE_PASSWORD").orNull
val testKeyAlias = providers.environmentVariable("ANDROID_TEST_KEY_ALIAS").orNull
val testKeyPassword = providers.environmentVariable("ANDROID_TEST_KEY_PASSWORD").orNull

// Optional AdMob IDs are injected at build time; leave blank until Play Store release.
fun buildConfigString(name: String): String {
    val raw = providers.environmentVariable(name).orNull.orEmpty()
        .trim()
        .replace("\r", "")
        .replace("\n", "")
    // Some CI secret values were accidentally saved with one leading "H".
    // Normalize only this exact malformed Web Client ID shape; never alter other values.
    val normalized = if (
        name == "GOOGLE_WEB_CLIENT_ID" &&
        Regex("^H[0-9]+-[A-Za-z0-9_-]+\\.apps\\.googleusercontent\\.com$").matches(raw)
    ) raw.drop(1) else raw

    return normalized
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
}


android {
    namespace = "com.newstar.live"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.newstar.live"
        minSdk = 26
        targetSdk = 35
        versionCode = 7
        versionName = "1.2.2"
        buildConfigField("String", "ADMOB_APP_ID", "\"" + buildConfigString("ADMOB_APP_ID") + "\"")
        buildConfigField("String", "ADMOB_BANNER_AD_UNIT_ID", "\"" + buildConfigString("ADMOB_BANNER_AD_UNIT_ID") + "\"")
        buildConfigField("String", "ADMOB_INTERSTITIAL_AD_UNIT_ID", "\"" + buildConfigString("ADMOB_INTERSTITIAL_AD_UNIT_ID") + "\"")
        buildConfigField("String", "ADMOB_REWARDED_AD_UNIT_ID", "\"" + buildConfigString("ADMOB_REWARDED_AD_UNIT_ID") + "\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"" + buildConfigString("GOOGLE_WEB_CLIENT_ID") + "\"")
    }

    signingConfigs {
        if (testStoreFile != null && testStorePassword != null && testKeyAlias != null && testKeyPassword != null) {
            create("test") {
                storeFile = file(testStoreFile)
                storePassword = testStorePassword
                keyAlias = testKeyAlias
                keyPassword = testKeyPassword
            }
        }
        if (releaseStoreFile != null && releaseStorePassword != null && releaseKeyAlias != null && releaseKeyPassword != null) {
            create("release") {
                storeFile = file(releaseStoreFile)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        // CI/test APK uses a separate package so it can be installed beside
        // any previously installed production New Star app. Google Android OAuth is registered for .test8.
        // Release keeps
        // the stable applicationId com.newstar.live.
        getByName("debug") {
            applicationIdSuffix = ".test8"
            versionNameSuffix = "-test"
            if (testStoreFile != null && testStorePassword != null && testKeyAlias != null && testKeyPassword != null) {
                signingConfig = signingConfigs.getByName("test")
            }
        }
        getByName("release") {
            isMinifyEnabled = false
            isShrinkResources = false
            if (releaseStoreFile != null && releaseStorePassword != null && releaseKeyAlias != null && releaseKeyPassword != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }


    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            // Use the Google-hosted Maven Central mirror to avoid transient Maven Central 429 throttling.
            it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
            it.testLogging {
                events("failed")
                exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
                showExceptions = true
                showCauses = true
                showStackTraces = true
            }
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.media3:media3-exoplayer:1.9.0")
    implementation("androidx.media3:media3-database:1.9.0")
    implementation("androidx.media3:media3-exoplayer-hls:1.9.0")
    implementation("androidx.media3:media3-exoplayer-dash:1.9.0")
    implementation("androidx.media3:media3-ui:1.9.0")
    implementation("androidx.media3:media3-transformer:1.9.0")
    implementation("androidx.media3:media3-effect:1.9.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.browser:browser:1.8.0")
    implementation("androidx.credentials:credentials:1.6.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.6.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.camera:camera-camera2:1.4.1")
    implementation("androidx.camera:camera-lifecycle:1.4.1")
    implementation("androidx.camera:camera-video:1.4.1")
    implementation("androidx.camera:camera-view:1.4.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.compose.runtime:runtime-livedata")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("androidx.work:work-testing:2.10.0")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("org.robolectric:robolectric:4.14.1")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.activity:activity-ktx:1.10.0")
    implementation("io.github.webrtc-sdk:android:150.7871.01")
}
