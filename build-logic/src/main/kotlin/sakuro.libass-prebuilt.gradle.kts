// Root-only: debug builds resolve :lib:lib_ass from the local prebuilt cache when it holds an
// AAR for the current key (see LibassPrebuilt). Release configurations are never touched.
import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import com.android.build.api.variant.LibraryAndroidComponentsExtension
import com.android.build.api.variant.Variant

check(project == rootProject) { "sakuro.libass-prebuilt applies to the root project only" }

if (LibassPrebuilt.enabled(project)) {
    val aar = LibassPrebuilt.aarFile(project)
    val pom = LibassPrebuilt.pomFile(project)
    if (aar.isFile && pom.isFile) {
        val coordinates = "${LibassPrebuilt.GROUP}:${LibassPrebuilt.ARTIFACT}:${LibassPrebuilt.key(project)}"
        logger.lifecycle("libass: debug builds use the prebuilt $coordinates (-Psakuro.libass.prebuilt=false to build it)")
        subprojects {
            configurations.configureEach {
                if (LibassPrebuilt.isDebugConfiguration(name)) {
                    resolutionStrategy.dependencySubstitution {
                        substitute(project(LibassPrebuilt.PROJECT_PATH))
                            .using(module(coordinates))
                            .because("prebuilt libass cache hit")
                    }
                }
            }
            // From an AAR, the prefab libass.so that :lib:libass-kt links against is also copied
            // into libass-kt's JNI output, next to the AAR's own jni/ copy. Both come from the
            // same build; keep one (debug variants only, and only on a cache hit).
            val pickLibass: (Variant) -> Unit = { it.packaging.jniLibs.pickFirsts.add("lib/*/libass.so") }
            plugins.withId("com.android.application") {
                extensions.getByType(ApplicationAndroidComponentsExtension::class.java)
                    .run { onVariants(selector().withBuildType("debug"), pickLibass) }
            }
            plugins.withId("com.android.library") {
                extensions.getByType(LibraryAndroidComponentsExtension::class.java)
                    .run { onVariants(selector().withBuildType("debug"), pickLibass) }
            }
        }
    }
}
