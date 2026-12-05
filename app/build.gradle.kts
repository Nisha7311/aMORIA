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

android {
    namespace = "com.twoverse.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.twoverse.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 11
        versionName = "0.7.0"
        buildConfigField("String", "SUPABASE_URL", config("SUPABASE_URL"))
        buildConfigField("String", "SUPABASE_ANON_KEY", config("SUPABASE_ANON_KEY"))
        // Optional: instant push (Firebase) and a call relay (TURN). See docs/SETUP.md.
        listOf(
            "FIREBASE_APP_ID", "FIREBASE_API_KEY", "FIREBASE_PROJECT_ID", "FIREBASE_SENDER_ID",
            "TURN_URL", "TURN_USERNAME", "TURN_PASSWORD",
        ).forEach { buildConfigField("String", it, config(it)) }
        // Phones only; leaving out emulator architectures keeps the calling library small.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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
