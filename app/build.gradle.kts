import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Signing: the environment (CI) first, else the git-ignored keystore/ folder.
val keystorePath: String? = System.getenv("KEYSTORE_PATH")
    ?: rootProject.file("keystore/namazim.jks").takeIf { it.exists() }?.absolutePath
val keystorePassword: String? = System.getenv("STORE_PASSWORD")
    ?: rootProject.file("keystore/password.txt").takeIf { it.exists() }?.readText()?.trim()

android {
    namespace = "com.namazim.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.namazim.app"
        minSdk = 26
        targetSdk = 36
        // The release workflow sets these from the tag: v1.2.3 -> "1.2.3" / 10203.
        versionCode = (System.getenv("VERSION_CODE") ?: "10000").toInt()
        versionName = System.getenv("VERSION_NAME") ?: "1.0.0"
    }

    androidResources {
        localeFilters += listOf("tr")
    }

    signingConfigs {
        if (keystorePath != null && keystorePassword != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = keystorePassword
                keyAlias = System.getenv("KEY_ALIAS") ?: "namazim"
                keyPassword = System.getenv("KEY_PASSWORD") ?: keystorePassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons)
    implementation(libs.activity.compose)
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.work.runtime)
    implementation(libs.coroutines.android)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.media3.datasource)
    implementation(libs.media3.database)

    testImplementation(libs.junit)
    // On a plain JVM org.json is a stub (the phone has the real one).
    testImplementation(libs.org.json)
}
