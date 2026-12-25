// Settings feature: playback, upscale presets and shaders, controls, advanced, about.
plugins {
    id("sakuro.feature")
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(project(":core:core-media"))
            implementation(project(":core:core-player"))
            implementation(project(":core:core-settings"))
            implementation(project(":core:core-upscale"))
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.multiplatform.settings.test)
        }
    }
}
