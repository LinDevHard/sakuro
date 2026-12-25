rootProject.name = "sakuro"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    includeBuild("build-logic")
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        // Test an unpublished library build: publishToMavenLocal there, then -PuseLocalUserShader here.
        if (providers.gradleProperty("useLocalUserShader").isPresent) {
            exclusiveContent {
                forRepository { mavenLocal() }
                filter { includeModule("io.github.lindevhard", "media3-usershader") }
            }
        }
        // Local cache of the debug libass AAR, written by :lib:lib_ass (see LibassPrebuilt).
        maven {
            name = "sakuroPrebuilt"
            url = uri(gradle.gradleUserHomeDir.resolve("caches/sakuro-prebuilt/maven"))
            mavenContent { includeGroup("sakuro.prebuilt") }
        }
    }
}

include(":androidApp")
include(":desktopApp")
include(":shared")
include(":core:core-designsystem")
include(":core:core-model")
include(":core:core-ui")
include(":core:core-player")
include(":core:core-upscale")
include(":core:core-adaptive")
include(":core:core-media")
include(":core:core-network")
include(":core:core-detect")
include(":core:core-settings")
include(":engine:engine-media3")
include(":engine:engine-mpv")
// Named lib_ass because the prefab package name is the project name, and upstream's
// libass-kt CMake looks for `find_package(lib_ass)`.
include(":lib:lib_ass")
project(":lib:lib_ass").projectDir = file("lib/libass")
include(":lib:libass-kt")
include(":lib:libass-media")
include(":engine:engine-fake")
include(":feature:feature-bench")
include(":feature:feature-library")
include(":feature:feature-network")
include(":feature:feature-opensubtitles")
include(":feature:feature-player")
include(":feature:feature-settings")
