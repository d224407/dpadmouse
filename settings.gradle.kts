pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // adb-kt and its SPAKE2 dependency are published on JitPack only.
        maven {
            url = uri("https://jitpack.io")
            content { includeGroupByRegex("com\\.github\\.rhythmcache.*") }
        }
    }
}

rootProject.name = "DpadMouse"
include(":app")
include(":baselineprofile")
