// Network sources: saved servers, credentials, SMB/WebDAV/FTP clients and discovery.
plugins {
    id("sakuro.kmp.library")
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(project(":core:core-model"))
            api(libs.kotlinx.coroutines.core)
            api(libs.multiplatform.settings)
            implementation(libs.multiplatform.settings.noarg)
            implementation(libs.kotlinx.serialization.json)
        }
        // The clients are plain JVM code: Android and desktop share them, and tests run them
        // against real servers without a device.
        val jvmSharedMain by creating {
            dependsOn(commonMain.get())
            dependencies {
                implementation(libs.smbj)
                implementation(libs.smbj.rpc)
                implementation(libs.ktor.client.core)
                implementation(libs.ktor.client.auth)
                implementation(libs.ktor.client.okhttp)
                implementation(libs.commons.net)
            }
        }
        androidMain.get().dependsOn(jvmSharedMain)
        val desktopMain by getting { dependsOn(jvmSharedMain) }
        commonTest.dependencies {
            implementation(libs.multiplatform.settings.test)
            implementation(libs.kotlinx.coroutines.test)
        }
        val desktopTest by getting {
            dependencies {
                implementation(libs.okhttp.tls)
                implementation(libs.ftpserver.core)
            }
        }
    }
}
