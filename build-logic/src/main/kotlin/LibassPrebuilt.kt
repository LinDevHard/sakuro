import org.gradle.api.Project
import java.io.File
import java.security.MessageDigest

/**
 * Local cache of the debug `:lib:lib_ass` AAR (libass and its native stack), so a fresh checkout
 * or git worktree does not rebuild the whole autotools/CMake stack for every ABI.
 *
 * The cache is a Maven repository under the Gradle user home (see settings.gradle.kts). Its
 * version is a hash of everything that shapes the native build: the checked-out commits of
 * the libass-android submodule tree, the build scripts and the NDK/CMake/AGP versions. A debug
 * build from source publishes its AAR there; later checkouts with the same key resolve the
 * AAR instead of the project in debug configurations only. Release variants always depend on
 * the project and build every native byte from source.
 *
 * Off on CI (`CI` env var set) and with `-Psakuro.libass.prebuilt=false`. Turn it off when
 * editing files inside third_party/libass-android: uncommitted submodule edits are not in the key.
 */
object LibassPrebuilt {
    const val GROUP = "sakuro.prebuilt"
    const val ARTIFACT = "lib_ass"
    const val PROJECT_PATH = ":lib:lib_ass"

    /** Bump to invalidate every cached AAR (e.g. when the AAR layout changes). */
    private const val SCHEMA = 1

    private const val SUBMODULE = "third_party/libass-android"

    /** Must match the repository declared in settings.gradle.kts. */
    fun repoDir(project: Project): File = project.gradle.gradleUserHomeDir.resolve("caches/sakuro-prebuilt/maven")

    fun enabled(project: Project): Boolean =
        System.getenv("CI").isNullOrEmpty() &&
            project.providers.gradleProperty("sakuro.libass.prebuilt").orNull?.toBoolean() != false

    /** Cache key; computed once per build and shared through the root project's extras. */
    fun key(project: Project): String {
        val root = project.rootProject
        val extras = root.extensions.extraProperties
        if (extras.has(EXTRA_KEY)) return extras.get(EXTRA_KEY) as String
        val key = computeKey(root)
        extras.set(EXTRA_KEY, key)
        return key
    }

    fun versionDir(project: Project): File = repoDir(project).resolve("${GROUP.replace('.', '/')}/$ARTIFACT/${key(project)}")

    fun aarFile(project: Project): File = versionDir(project).resolve("$ARTIFACT-${key(project)}.aar")

    fun pomFile(project: Project): File = versionDir(project).resolve("$ARTIFACT-${key(project)}.pom")

    fun pom(version: String): String =
        """
        <?xml version="1.0" encoding="UTF-8"?>
        <project xmlns="http://maven.apache.org/POM/4.0.0">
          <modelVersion>4.0.0</modelVersion>
          <groupId>$GROUP</groupId>
          <artifactId>$ARTIFACT</artifactId>
          <version>$version</version>
          <packaging>aar</packaging>
        </project>
        """.trimIndent() + "\n"

    /** Debug-only classpaths: `debugCompileClasspath`, `fossDebugRuntimeClasspath`, ... */
    fun isDebugConfiguration(name: String): Boolean =
        name.contains("debug", ignoreCase = true) && !name.contains("release", ignoreCase = true)

    private const val EXTRA_KEY = "sakuro.libass.prebuilt.key"

    private fun computeKey(root: Project): String {
        val digest = MessageDigest.getInstance("SHA-256")
        fun add(label: String, value: String) = digest.update("$label=$value\n".toByteArray())
        add("schema", SCHEMA.toString())
        // Checked-out commit of every (nested) submodule; status prefixes (+, -, U) dropped.
        val status = root.providers.exec {
            workingDir = root.rootDir
            commandLine("git", "submodule", "status", "--recursive", SUBMODULE)
            isIgnoreExitValue = true
        }.standardOutput.asText.get()
        status.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
            val (sha, path) = line.trimStart('+', '-', 'U').split(' ').let { it[0] to it.getOrElse(1) { "" } }
            add("submodule:$path", sha)
        }
        listOf(
            "tools/native/prepare-libass.sh",
            "tools/native/libass-git-describe.sh",
            "lib/libass/build.gradle.kts",
            "build-logic/src/main/kotlin/NativeAbis.kt",
            "build-logic/src/main/kotlin/LibassPrebuilt.kt",
        ).forEach { path -> add("file:$path", sha256(root.file(path).readBytes())) }
        val libs = root.file("gradle/libs.versions.toml").readText()
        listOf("agp", "ndk", "cmake").forEach { name ->
            add("version:$name", Regex("""(?m)^$name\s*=\s*"([^"]+)"""").find(libs)?.groupValues?.get(1).orEmpty())
        }
        return digest.digest().joinToString("") { "%02x".format(it) }.take(16)
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
