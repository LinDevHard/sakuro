plugins {
    id("sakuro.android.library")
}

// Media3 integration of libass (upstream lib_ass_media): MKV extractor with font attachments,
// ASS parser factory, renderer and the overlay views. Built from third_party sources.
val upstream = rootProject.file("third_party/libass-android/lib_ass_media")

// Media3 1.12 changed SubtitleParser.parse to use the JDK Consumer.
// Adapt the pinned libass sources without modifying the submodule.
abstract class PrepareLibassMedia : DefaultTask() {
    @get:InputDirectory abstract val upstreamDir: DirectoryProperty
    @get:OutputDirectory abstract val sourcesDir: DirectoryProperty
    @get:Inject abstract val fs: FileSystemOperations

    @TaskAction
    fun prepare() {
        fs.sync {
            from(upstreamDir)
            into(sourcesDir)
            filesMatching("**/*.kt") {
                filter { line: String ->
                    line.replace("import androidx.media3.common.util.Consumer", "import java.util.function.Consumer")
                }
            }
        }
    }
}

val prepareLibassMedia = tasks.register<PrepareLibassMedia>("prepareLibassMedia") {
    upstreamDir.set(upstream.resolve("src/main/java"))
}

android {
    namespace = "io.github.peerless2012.exo"
    defaultConfig {
        upstream.resolve("consumer-rules.pro").takeIf { it.exists() }?.let { consumerProguardFiles(it) }
    }
    sourceSets["main"].apply {
        manifest.srcFile(upstream.resolve("src/main/AndroidManifest.xml"))
    }
}

androidComponents.onVariants { variant ->
    variant.sources.kotlin?.addGeneratedSourceDirectory(prepareLibassMedia, PrepareLibassMedia::sourcesDir)
}

dependencies {
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.annotation.experimental)
    api(libs.media3.exoplayer)
    implementation(libs.media3.ui)
    implementation(libs.media3.effect)
    api(project(":lib:libass-kt"))
    runtimeOnly(project(":lib:lib_ass"))
}
