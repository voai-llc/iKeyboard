import java.util.Properties
import org.gradle.api.tasks.testing.logging.TestExceptionFormat

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Keep the signing folder: updates only install over an app signed with the same key.
val signingFile = rootProject.file("signing/twinkeys.properties")

android {
    namespace = "im.voai.twinkeys"
    compileSdk = 37
    defaultConfig {
        applicationId = "im.voai.twinkeys"
        minSdk = 30
        targetSdk = 36
        versionCode = 24
        versionName = "1.16.1"
    }
    if (signingFile.exists()) {
        val key = Properties().apply { signingFile.inputStream().use { load(it) } }
        signingConfigs {
            create("release") {
                storeFile = rootProject.file("signing/twinkeys.jks")
                storePassword = key.getProperty("password")
                keyAlias = "twinkeys"
                keyPassword = key.getProperty("password")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            if (signingFile.exists()) signingConfig = signingConfigs.getByName("release")
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions.unitTests {
        isIncludeAndroidResources = true
        all {
            it.maxHeapSize = "1500m"
            it.testLogging { events("passed", "failed"); exceptionFormat = TestExceptionFormat.FULL; showStandardStreams = true }
        }
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    // Liquid glass: https://github.com/Kyant0/AndroidLiquidGlass (Apache 2.0)
    implementation("io.github.kyant0:backdrop:2.0.1")
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.lifecycle:lifecycle-runtime:2.9.4")
    implementation("androidx.savedstate:savedstate:1.3.3")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
