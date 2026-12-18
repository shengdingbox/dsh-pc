import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import java.io.File

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation(compose.foundation)
    implementation(compose.material3)
    implementation(compose.ui)
    implementation(libs.kotlinx.coroutines.core)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:${libs.versions.kotlinxCoroutines.get()}")
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation("net.java.dev.jna:jna-platform:5.14.0")
    implementation("org.apache.pdfbox:pdfbox:2.0.31")
    implementation("org.openjfx:javafx-base:21.0.5:win")
    implementation("org.openjfx:javafx-graphics:21.0.5:win")
    implementation("org.openjfx:javafx-media:21.0.5:win")
    implementation("org.openjfx:javafx-swing:21.0.5:win")
    implementation("org.openjfx:javafx-controls:21.0.5:win")
    implementation("org.openjfx:javafx-web:21.0.5:win")
    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation("com.squareup.okhttp3:mockwebserver:${libs.versions.okhttp.get()}")
}

compose.desktop {
    application {
        mainClass = "com.clarklevis.dsh.desktop.MainKt"
        val exeSuffix = if (System.getProperty("os.name").lowercase().contains("win")) ".exe" else ""
        fun hasPackagingTools(dir: String): Boolean {
            val bin = File(dir, "bin")
            return File(bin, "jpackage$exeSuffix").isFile && File(bin, "jlink$exeSuffix").isFile
        }
        val explicitJavaHome = providers.environmentVariable("DESKTOP_JAVA_HOME").orNull
            ?: providers.gradleProperty("desktop.javaHome").orNull
        val toolchainJavaHome = javaToolchains.compilerFor {
            languageVersion.set(JavaLanguageVersion.of(17))
        }.map { it.metadata.installationPath.asFile.absolutePath }.orNull
        listOfNotNull(explicitJavaHome, toolchainJavaHome)
            .firstOrNull(::hasPackagingTools)
            ?.let { javaHome = it }
        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = "Whaleness Desktop"
            packageVersion = "1.0.0"
            description = "Whaleness Windows Desktop Client (KMP / Compose Desktop)"
            vendor = "Whaleness"
        }
    }
}
