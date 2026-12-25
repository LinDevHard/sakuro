import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Desktop/JVM UI sandbox entry point (docs/architecture.md §3.2): FakePlayerEngine only.
plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    id("sakuro.detekt")
    id("sakuro.module-rules")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(project(":core:core-model"))
    implementation(project(":core:core-player"))
    implementation(project(":core:core-ui"))
    implementation(project(":core:core-upscale"))
    implementation(project(":core:core-adaptive"))
    implementation(project(":core:core-media"))
    implementation(project(":core:core-network"))
    implementation(project(":core:core-detect"))
    implementation(project(":core:core-settings"))
    implementation(project(":engine:engine-fake"))

    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.decompose)
    implementation(libs.decompose.extensions.compose)
    implementation(libs.koin.core)
}

// Native installers need a numeric MAJOR.MINOR.PATCH, and macOS requires MAJOR > 0, so a 0.x
// Android version maps to 1.x here. Missing parts default to 0 ("1.0" -> "1.0.0") and a
// pre-release or build suffix is dropped ("0.3.0-beta1" -> "1.3.0").
val desktopPackageVersion = providers.gradleProperty("sakuro.versionName").get().let { name ->
    val parts = name.substringBefore('-').substringBefore('+').split('.').map {
        it.toIntOrNull() ?: error("sakuro.versionName '$name' must be numeric MAJOR[.MINOR[.PATCH]]")
    }
    require(parts.size <= 3) { "sakuro.versionName '$name' has more than three parts" }
    val (major, minor, patch) = parts + List(3 - parts.size) { 0 }
    "${major.coerceAtLeast(1)}.$minor.$patch"
}

compose.desktop {
    application {
        mainClass = "com.rinwave.sakuro.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "Sakuro"
            packageVersion = desktopPackageVersion
        }
    }
}
