// Adaptive upscaling: fits the chosen chain to heat, battery and dropped frames.
plugins {
    id("sakuro.kmp.library")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(project(":core:core-model"))
            api(project(":core:core-player"))
            implementation(project(":core:core-upscale"))
        }
        commonTest.dependencies {
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
