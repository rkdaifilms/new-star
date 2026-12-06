plugins { id("com.android.application"); id("org.jetbrains.kotlin.android"); id("org.jetbrains.kotlin.plugin.compose") }

val releaseStoreFile = providers.environmentVariable("ANDROID_KEYSTORE_FILE").orNull
val releaseStorePassword = providers.environmentVariable("ANDROID_KEYSTORE_PASSWORD").orNull
val releaseKeyAlias = providers.environmentVariable("ANDROID_KEY_ALIAS").orNull
val releaseKeyPassword = providers.environmentVariable("ANDROID_KEY_PASSWORD").orNull
val ciDebugStoreFile = providers.environmentVariable("ANDROID_KEYSTORE_FILE").orNull?.let(::file)
val ciDebugStorePassword = providers.environmentVariable("ANDROID_KEYSTORE_PASSWORD").orNull
val ciDebugKeyAlias = providers.environmentVariable("ANDROID_KEY_ALIAS").orNull
val ciDebugKeyPassword = providers.environmentVariable("ANDROID_KEY_PASSWORD").orNull
val androidSigningSha1 = providers.environmentVariable("ANDROID_SIGNING_SHA1").orNull
    ?.trim()
    ?.takeIf { it.isNotBlank() }
    ?: ""
// The OAuth Web client ID is a public identifier, not a secret. Keep a safe
// project-specific fallback so CI/local APKs never silently ship an empty ID.
val googleWebClientId = providers.environmentVariable("GOOGLE_WEB_CLIENT_ID").orNull
    ?.trim()
    ?.takeIf { it.isNotBlank() }
    ?: "547321351758-rf4artjlkrq6t258h352uktf3bch44dk.apps.googleusercontent.com"
val googleAndroidClientId = providers.environmentVariable("GOOGLE_ANDROID_CLIENT_ID").orNull
    ?.trim()
    ?.takeIf { it.isNotBlank() }
    ?: "547321351758-dcu9jevcs9hgr1s97flv52dpv2fgj1d2.apps.googleusercontent.com"

android {
    namespace = "com.newstar.live"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.newstar.live"
        minSdk = 26
        targetSdk = 35
        versionCode = 7
        versionName = "1.2.2"
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${googleWebClientId}\"")
        buildConfigField("String", "GOOGLE_ANDROID_CLIENT_ID", "\"${googleAndroidClientId}\"")
        buildConfigField("String", "GOOGLE_ANDROID_PACKAGE", "\"com.newstar.live\"")
        buildConfigField("String", "GOOGLE_ANDROID_SHA1", "\"${androidSigningSha1}\"")
    }

    signingConfigs {
        if (ciDebugStoreFile != null && ciDebugStorePassword != null && ciDebugKeyAlias != null && ciDebugKeyPassword != null) {
            create("ciDebug") {
                storeFile = ciDebugStoreFile
                storePassword = ciDebugStorePassword
                keyAlias = ciDebugKeyAlias
                keyPassword = ciDebugKeyPassword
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
        getByName("debug") {
            if (ciDebugStoreFile != null && ciDebugStorePassword != null && ciDebugKeyAlias != null && ciDebugKeyPassword != null) {
                signingConfig = signingConfigs.getByName("ciDebug")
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
    buildFeatures { compose = true; buildConfig = true }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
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
    testImplementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.activity:activity-ktx:1.10.0")
    implementation("io.github.webrtc-sdk:android:150.7871.01")
}
