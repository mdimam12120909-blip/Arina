import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.arina.assistant"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.arina.assistant"
        minSdk = 26
        targetSdk = 34
        // Each CI build has a higher number than the last, so Android always accepts it as an update.
        versionCode = (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 4).coerceAtLeast(5)
        versionName = "9 Lumen"

        buildConfigField("String", "GEMINI_API_KEY", "\"${localProps.getProperty("GEMINI_API_KEY", "").trim()}\"")
        buildConfigField("String", "CARTESIA_API_KEY", "\"${localProps.getProperty("CARTESIA_API_KEY", "").trim()}\"")
        buildConfigField("String", "TAVILY_API_KEY", "\"${localProps.getProperty("TAVILY_API_KEY", "").trim()}\"")
        buildConfigField("String", "CARTESIA_VOICE_ID", "\"${localProps.getProperty("CARTESIA_VOICE_ID", "").trim()}\"")
    }

    // One fixed key for every build, so a new APK installs over the old one and keeps its data and permissions.
    // (A debug-only key kept in the repo on purpose; it protects nothing secret.)
    signingConfigs {
        getByName("debug") {
            storeFile = file("ariauri-debug.keystore")
            storePassword = "android"
            keyAlias = "ariauri"
            keyPassword = "android"
        }
    }

    // Two apps from one code base: "user" is Entrion for everyone; "admin" is the console only, installed next to it.
    flavorDimensions += "edition"
    productFlavors {
        create("user") {
            dimension = "edition"
            buildConfigField("boolean", "ADMIN_APP", "false")
            buildConfigField("boolean", "ENTRIX", "false")
        }
        // Entrix: the next generation. Same accounts, data and Admin console as Entrion, its own look, installs next to it.
        create("entrix") {
            dimension = "edition"
            applicationIdSuffix = ".entrix"
            versionNameSuffix = "-entrix"
            buildConfigField("boolean", "ADMIN_APP", "false")
            buildConfigField("boolean", "ENTRIX", "true")
        }
        create("admin") {
            dimension = "edition"
            applicationIdSuffix = ".admin"
            versionNameSuffix = "-admin"
            buildConfigField("boolean", "ADMIN_APP", "true")
            buildConfigField("boolean", "ENTRIX", "false")
        }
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
    kotlinOptions { jvmTarget = "17" }
    // The hand and face models are memory-mapped straight from the APK, so they must not be compressed.
    androidResources { noCompress += listOf("task", "tflite") }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.00")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.fragment:fragment-ktx:1.8.3")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.savedstate:savedstate-ktx:1.2.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.android.gms:play-services-auth:21.2.0")
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // Entrix only: camera + on-device hand and face understanding (Entrion stays exactly as it was).
    "entrixImplementation"("androidx.camera:camera-core:1.3.4")
    "entrixImplementation"("androidx.camera:camera-camera2:1.3.4")
    "entrixImplementation"("androidx.camera:camera-lifecycle:1.3.4")
    "entrixImplementation"("androidx.camera:camera-view:1.3.4")
    "entrixImplementation"("com.google.mediapipe:tasks-vision:0.10.14")
}
