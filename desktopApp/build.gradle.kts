import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    implementation(projects.ui)
    implementation(projects.server)
    implementation(libs.koog.anthropic)
    implementation(libs.koog.executor)
    implementation(libs.koog.http.ktor)
    implementation(libs.koog.ollama)
    implementation(libs.koog.openai)
    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutines.swing)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.androidx.lifecycle.viewmodel.compose)
    testImplementation(libs.kotlinx.coroutines.test)
}

compose.desktop {
    application {
        mainClass = "dev.fieldnote.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "Fieldnote"
            packageVersion = "1.0.0"
            description = "Offline survey data collection with quality checks during the interview"
            vendor = "Fieldnote contributors"
            modules("java.net.http", "java.sql", "jdk.unsupported")
        }
    }
}

// `./gradlew :desktopApp:test -Pscreenshots=docs/screenshots` writes the rendered screens for the README.
tasks.test {
    providers.gradleProperty(
        "screenshots"
    ).orNull?.let { systemProperty("fieldnote.screenshots", rootProject.file(it).absolutePath) }
}
