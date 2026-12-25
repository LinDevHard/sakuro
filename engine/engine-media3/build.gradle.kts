plugins {
    id("sakuro.android.library")
}

android {
    namespace = "com.rinwave.sakuro.engine.media3"
    packaging.jniLibs.pickFirsts += setOf("lib/*/libass.so", "lib/*/libc++_shared.so")
    defaultConfig {
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
    }
}

dependencies {
    androidTestImplementation(libs.androidx.test.runner)
    api(project(":core:core-player"))
    implementation(project(":core:core-upscale"))
    api(libs.media3.usershader)
    implementation(libs.kotlinx.coroutines.android)
    api(libs.media3.exoplayer)
    // Network streams: DefaultMediaSourceFactory picks these up by reflection.
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.exoplayer.dash)
    implementation(libs.media3.datasource)
    implementation(libs.media3.database)
    // Background playback: MediaSessionService, notification, lock screen and headset controls.
    implementation(libs.media3.session)
    // Legacy subtitle code pages (Windows-1251, Shift_JIS, GBK …); Android hides ICU's detector.
    implementation(libs.juniversalchardet)
    // libass for full ASS/SSA rendering, built from third_party sources (see lib/libass*).
    implementation(project(":lib:libass-media"))
    implementation(libs.media3.ui)
    implementation(libs.media3.effect)
    api(libs.media3.common)

    testImplementation(kotlin("test"))
}

// Build the pinned LGPL FFmpeg sources for every product ABI, including FOSS.
val ffmpegOutput = layout.buildDirectory.dir("ffmpeg-libs")
val sdk = androidComponents.sdkComponents.sdkDirectory
val buildFfmpeg by tasks.registering(Exec::class) {
    val script = rootProject.file("tools/native/build-ffmpeg.sh")
    val ndk = libs.versions.ndk.get()
    inputs.property("ndkVersion", ndk)
    inputs.property("abis", NativeAbis.ALL)
    inputs.files(script, fileTree("src/main/cpp"))
    inputs.files(rootProject.fileTree("third_party/ffmpeg") { exclude(".git", ".git/**") })
    outputs.dir(ffmpegOutput)
    commandLine(
        script, sdk.get().dir("ndk/$ndk"), layout.buildDirectory.dir("ffmpeg").get(),
        ffmpegOutput.get(), *NativeAbis.ALL.toTypedArray(),
    )
}
android.sourceSets["main"].jniLibs.srcDir(ffmpegOutput.get().asFile)
tasks.named("preBuild") { dependsOn(buildFfmpeg) }
