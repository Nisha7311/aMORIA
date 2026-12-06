import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use(::load)
}

fun config(name: String): String {
    val value = localProps.getProperty(name) ?: System.getenv(name) ?: ""
    return "\"" + value.trim().replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}

// The DuoVerse game, exported from Unity and packaged as a library by
// duoverse-unity/tools/package-game.ps1. Without it Amoria still builds, minus the game.
val gameLibrary = file("libs/unityLibrary-release.aar")

android {
    namespace = "com.twoverse.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.twoverse.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 13
        versionName = "0.9.0"
        buildConfigField("String", "SUPABASE_URL", config("SUPABASE_URL"))
        buildConfigField("String", "SUPABASE_ANON_KEY", config("SUPABASE_ANON_KEY"))
        // Optional: instant push (Firebase) and a call relay (TURN). See docs/SETUP.md.
        listOf(
            "FIREBASE_APP_ID", "FIREBASE_API_KEY", "FIREBASE_PROJECT_ID", "FIREBASE_SENDER_ID",
            "TURN_URL", "TURN_USERNAME", "TURN_PASSWORD",
        ).forEach { buildConfigField("String", it, config(it)) }
        // Phones only; leaving out emulator architectures keeps the calling library small.
        // The game is 64-bit only, so a build that contains it is too.
        ndk { abiFilters += if (gameLibrary.exists()) listOf("arm64-v8a") else listOf("arm64-v8a", "armeabi-v7a") }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    packaging {
        jniLibs {
            // Unity loads its engine libraries from files.
            useLegacyPackaging = gameLibrary.exists()
            pickFirsts += "**/libc++_shared.so"
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    if (gameLibrary.exists()) {
        implementation(files(gameLibrary))
        // What the exported game library itself depends on.
        implementation("androidx.appcompat:appcompat:1.6.1")
        implementation("androidx.constraintlayout:constraintlayout:2.1.4")
        implementation("androidx.games:games-activity:4.4.0")
        implementation("androidx.games:games-frame-pacing:2.1.2")
    }
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.compose)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(platform(libs.supabase.bom))
    implementation(libs.supabase.auth)
    implementation(libs.supabase.postgrest)
    implementation(libs.supabase.realtime)
    implementation(libs.supabase.storage)
    implementation(libs.coil.compose)
    implementation(libs.coil.gif)
    implementation(libs.coil.video)
    implementation(libs.work.runtime)
    implementation(libs.firebase.messaging)
    implementation(libs.webrtc)
    implementation(libs.ktor.okhttp)
    implementation(libs.serialization.json)
    implementation(libs.coroutines.android)
    implementation(libs.zxing.core)
    implementation(libs.code.scanner)

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
}
