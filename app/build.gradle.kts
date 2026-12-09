import java.util.Properties

plugins {
    alias(libs.plugins.android.application) // AGP 9: Kotlin is built in, no kotlin-android plugin needed
    alias(libs.plugins.kotlin.compose)
}

// --- Release signing: read from keystore.properties if present -------------------------------
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val hasReleaseKeystore = keystoreProps.getProperty("storeFile") != null

android {
    namespace = "app.dpadmouse"
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig {
        applicationId = "app.dpadmouse"
        minSdk = 26
        targetSdk = 36
        // CI passes -PappVersionCode / -PappVersionName so every release has a higher version.
        versionCode = providers.gradleProperty("appVersionCode").orNull?.toIntOrNull() ?: 1
        versionName = providers.gradleProperty("appVersionName").orNull ?: "1.0.0"
        // "owner/repo" for the update check; empty (check disabled) outside CI.
        buildConfigField("String", "UPDATE_REPO", "\"${System.getenv("GITHUB_REPOSITORY") ?: ""}\"")
    }

    buildFeatures {
        buildConfig = true   // BuildConfig.DEBUG ...
        compose = true
        aidl = true   // Shizuku user service interface
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
        }
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        // ------------------------------------------------------------------ DEBUG
        // Goal: easiest debugging. No minify, keep class/line names, verbose logging,
        // installs side by side with the release build (.debug suffix).
        debug {
            isDebuggable = true
            isMinifyEnabled = false
            isShrinkResources = false
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            manifestPlaceholders["appLabel"] = "DpadMouse (debug)"
            signingConfig = signingConfigs.getByName("debug")
        }

        // ------------------------------------------------------------------ RELEASE
        release {
            isDebuggable = false
            isMinifyEnabled = true      // R8
            isShrinkResources = true
            manifestPlaceholders["appLabel"] = "DpadMouse"
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Sign with the real key if keystore.properties exists; otherwise sign with the debug key
            // so it can still be installed for testing (NOT for distribution).
            signingConfig = if (hasReleaseKeystore) signingConfigs.getByName("release")
            else signingConfigs.getByName("debug")
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = true
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/*.md", "/META-INF/versions/**/OSGI-INF/MANIFEST.MF")
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)

    // Shell access: adb-kt (TCP + wireless debugging TLS/pairing) and Shizuku
    implementation(libs.adb.kt)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)

    // Debug only: automatic leak detection (self-installing, no code needed)
    debugImplementation(libs.leakcanary)

    testImplementation(libs.junit)
}
