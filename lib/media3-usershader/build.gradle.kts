plugins {
    id("sakuro.android.library")
}

// mpv user-shader runtime for Media3: parses mpv `.glsl` hooks and runs the
// multi-pass graph as a single GlEffect. Independent of Sakuro code on purpose,
// so it can later be published on its own.
android {
    namespace = "com.rinwave.media3.usershader"
    defaultConfig {
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    // On-device GL tests reuse the JVM tests' third-party shader fixtures.
    sourceSets["androidTest"].assets.srcDir("src/test/resources")
    // The oracle case list's parser: the device test runs the cases, the JVM
    // test checks the list against the fixtures.
    sourceSets["test"].kotlin.srcDir("src/sharedTest/kotlin")
    sourceSets["androidTest"].kotlin.srcDir("src/sharedTest/kotlin")
}

kotlin {
    explicitApi()
}

dependencies {
    api(libs.media3.effect)
    api(libs.media3.common)

    testImplementation(kotlin("test"))

    androidTestImplementation(kotlin("test"))
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
}
