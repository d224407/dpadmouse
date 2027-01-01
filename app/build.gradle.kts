import java.util.Properties

plugins {
    alias(libs.plugins.android.application) // AGP 9: Kotlin is built in, no kotlin-android plugin needed
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.androidx.baselineprofile)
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
        compose = true
        buildConfig = true   // BuildConfig.DEBUG ...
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
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
        // The Bouncy Castle artifacts carry identical license files.
        resources.pickFirsts += "META-INF/LICENSE.md"
    }
}

// Profile generation installs next to the real app, which may be signed with a different key.
androidComponents {
    onVariants(selector().withBuildType("nonMinifiedRelease")) { variant ->
        variant.applicationId.set("app.dpadmouse.profile")
        // Register both inputs explicitly after the profile plugin has set up release sources.
        // The custom directory is outside all standard source sets, including production release.
        variant.sources.manifests.addStaticManifestFile("src/profileDriver/AndroidManifest.xml")
        checkNotNull(variant.sources.kotlin) { "No Kotlin sources for nonMinifiedRelease" }
            .addStaticSourceDirectory("src/profileDriver/kotlin")
        variant.manifestPlaceholders.put("appLabel", "DpadMouse (profile)")
    }
}

dependencies {
    baselineProfile(project(":baselineprofile"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    // Installs the baseline profile for APKs that do not come from a store.
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.adb.kt)
    implementation(libs.bouncycastle.prov)
    implementation(libs.bouncycastle.pkix)
    implementation(libs.bouncycastle.tls)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)

    // Debug only: automatic leak detection (self-installing, no code needed)
    debugImplementation(libs.leakcanary)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

// Keep the app and its ADB stack, which ships no profile. Compose and AndroidX bring their own.
baselineProfile {
    filter {
        exclude("app.dpadmouse.profileonly.**") // first match wins
        include("app.dpadmouse.**")
        include("io.github.rhythmcache.**")
        include("org.bouncycastle.**")
    }
}
