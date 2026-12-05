import com.android.build.api.artifact.SingleArtifact

plugins {
    id("sakuro.android.library")
}

// libass and its native stack (freetype, harfbuzz, fribidi, fontconfig, expat, libunibreak),
// built from the pinned sources in third_party/libass-android (git submodules) so F-Droid can
// rebuild every native byte. Mirrors upstream lib_ass/build.gradle.kts; upstream's own Gradle
// build cannot be included because it uses a different AGP.
val upstream = rootProject.file("third_party/libass-android/lib_ass")

android {
    namespace = "io.github.peerless2012.ass"
    ndkVersion = libs.versions.ndk.get()
    defaultConfig {
        upstream.resolve("consumer-rules.pro").takeIf { it.exists() }?.let { consumerProguardFiles(it) }
        ndk { abiFilters += NativeAbis.ALL }
        externalNativeBuild {
            cmake {
                arguments += listOf("-DANDROID_STL=c++_shared")
                // Reproducible native output: no checkout paths in the binaries.
                cFlags += NativeAbis.reproducibleFlags(rootDir)
                cppFlags += NativeAbis.reproducibleFlags(rootDir)
            }
        }
    }
    buildTypes {
        release {
            externalNativeBuild {
                cmake {
                    arguments += "-DCMAKE_BUILD_TYPE=Release"
                    // Reproducibility: the linker hashes the unstripped file (debug info with
                    // AGP's per-checkout .cxx hash and the CMake-built deps' absolute paths) into
                    // the GNU build-id. The shipped .so is stripped, so drop the build-id instead.
                    arguments += "-DCMAKE_SHARED_LINKER_FLAGS=-Wl,--build-id=none"
                    cFlags += "-g0"
                    cppFlags += "-g0"
                }
            }
        }
    }
    sourceSets["main"].manifest.srcFile(upstream.resolve("src/main/AndroidManifest.xml"))
    externalNativeBuild {
        cmake {
            path = upstream.resolve("src/main/cpp/CMakeLists.txt")
            version = libs.versions.cmake.get()
        }
    }
    buildFeatures { prefabPublishing = true }
    prefab {
        create("ass") { headers = upstream.resolve("src/main/cpp/include").path }
    }
}

// libass-cmake builds several components with autotools; their `configure` scripts are
// generated, not checked in, so create them before CMake configures the native build.
val prepareLibassSources by tasks.registering(Exec::class) {
    description = "Runs the autogen step of the vendored libass native stack."
    commandLine(rootProject.file("tools/native/prepare-libass.sh"))
    inputs.file(rootProject.file("tools/native/prepare-libass.sh"))
    outputs.upToDateWhen { false }
}

tasks.configureEach {
    if (name.startsWith("configureCMake") || name.startsWith("buildCMake") || name.startsWith("externalNativeBuild")) {
        dependsOn(prepareLibassSources)
    }
}

// Debug builds from source fill the local prebuilt cache, so the next checkout or worktree with
// the same native inputs skips this build (see LibassPrebuilt). Release output is never cached.
if (LibassPrebuilt.enabled(project)) {
    val cacheAar = LibassPrebuilt.aarFile(project)
    val cachePom = LibassPrebuilt.pomFile(project)
    val pomText = LibassPrebuilt.pom(LibassPrebuilt.key(project))
    val debugAar = objects.fileProperty()
    androidComponents {
        onVariants(selector().withBuildType("debug")) { variant ->
            debugAar.set(variant.artifacts.get(SingleArtifact.AAR))
        }
    }
    val publishLibassPrebuilt by tasks.registering {
        description = "Stores the debug libass AAR in the local prebuilt cache."
        inputs.file(debugAar)
        onlyIf { !cacheAar.isFile || !cachePom.isFile }
        doLast {
            cacheAar.parentFile.mkdirs()
            val tmp = File(cacheAar.parentFile, "${cacheAar.name}.tmp")
            debugAar.get().asFile.copyTo(tmp, overwrite = true)
            cachePom.writeText(pomText)
            check(tmp.renameTo(cacheAar)) { "cannot move $tmp to $cacheAar" }
            logger.lifecycle("libass: cached debug AAR as $cacheAar")
        }
    }
    tasks.matching { it.name == "externalNativeBuildDebug" }.configureEach { finalizedBy(publishLibassPrebuilt) }
}
