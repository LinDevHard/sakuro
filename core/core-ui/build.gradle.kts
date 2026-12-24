// Shared presentation helpers over domain types: localized labels, the engine
// video surface contract, file pickers, diagnostics sharing and Decompose helpers.
plugins {
    id("sakuro.kmp.compose.library")
}

// AppInfo.VERSION comes from sakuro.versionName in gradle.properties, the same
// source the Android and desktop apps use, so it cannot drift between releases.
val generateAppVersion = tasks.register("generateAppVersion") {
    // Locals only: the doLast action must not capture the build script object.
    val appVersionName = providers.gradleProperty("sakuro.versionName")
    val outputDir = layout.buildDirectory.dir("generated/appVersion/commonMain/kotlin")
    inputs.property("versionName", appVersionName)
    outputs.dir(outputDir)
    doLast {
        val file = outputDir.get().file("com/rinwave/sakuro/core/ui/AppVersion.kt").asFile
        file.parentFile.mkdirs()
        file.writeText(
            """
            |// Generated from sakuro.versionName in gradle.properties. Do not edit.
            |package com.rinwave.sakuro.core.ui
            |
            |internal const val APP_VERSION_NAME = "${appVersionName.get()}"
            |""".trimMargin(),
        )
    }
}

kotlin {
    sourceSets {
        commonMain {
            kotlin.srcDir(generateAppVersion)
        }
        commonMain.dependencies {
            api(project(":core:core-model"))
            api(project(":core:core-player"))
            implementation(project(":core:core-upscale"))
            implementation(project(":core:core-designsystem"))
            api(libs.decompose)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.lucide.icons)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
        }
    }
}
