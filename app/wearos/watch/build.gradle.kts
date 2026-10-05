import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// The Hermes address and key are read at build time from config/hermes.local.properties at the repo root. Copy config/config.example.properties to start.
// If that file is missing both are empty and the build still passes.
val hermesProperties = Properties().apply {
    rootDir.resolve("../../config/hermes.local.properties").takeIf { it.isFile }?.inputStream()?.use(::load)
}

fun hermesSetting(key: String): String = hermesProperties.getProperty(key).orEmpty().trim()

fun quoted(value: String): String = "\"${value.replace("\\", "\\\\").replace("\"", "\\\"")}\""

android {
    namespace = "com.reynolds.pixelclaude.watch"
    compileSdk { version = release(37) }

    defaultConfig {
        applicationId = "com.reynolds.pixelclaude"
        minSdk = 30
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"

        buildConfigField("String", "HERMES_BASE_URL", quoted(hermesSetting("hermes.baseUrl")))
        buildConfigField("String", "HERMES_API_KEY", quoted(hermesSetting("hermes.apiKey")))
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.wear.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.wear.tiles)
    implementation(libs.androidx.wear.protolayout)
    implementation(libs.guava)
    implementation(project(":chat"))
    implementation(project(":hermes"))
}
