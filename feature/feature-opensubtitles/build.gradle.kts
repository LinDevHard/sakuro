// OpenSubtitles feature: subtitle search, the account and the downloaded files.
plugins {
    id("sakuro.feature")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(project(":core:core-network"))
            implementation(project(":core:core-settings"))
        }
        commonTest.dependencies {
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
