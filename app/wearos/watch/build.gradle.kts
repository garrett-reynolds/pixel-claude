import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// The API key is read at build time from config/claude.local.properties at the repo root.
// If that file is missing the key is empty and the build still passes.
val claudeApiKey: String = rootDir.resolve("../../config/claude.local.properties")
    .takeIf { it.isFile }
    ?.let { file -> Properties().apply { file.inputStream().use(::load) }.getProperty("claude.apiKey") }
    ?.trim()
    .orEmpty()

android {
    namespace = "com.reynolds.pixelclaude.watch"
    compileSdk { version = release(37) }

    defaultConfig {
        applicationId = "com.reynolds.pixelclaude"
        minSdk = 30
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"

        buildConfigField("String", "CLAUDE_API_KEY", "\"${claudeApiKey.replace("\\", "\\\\").replace("\"", "\\\"")}\"")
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
    implementation(project(":claude"))
}
