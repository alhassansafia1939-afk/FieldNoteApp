import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    explicitApi()
    compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

/** The production build of the web self-fill app, produced by :webApp. */
val webApp: Configuration by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
}

dependencies {
    api(projects.data)
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.server.status.pages)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.logback.classic)
    webApp(project(path = ":webApp", configuration = "webDistribution"))

    testImplementation(libs.kotlin.test)
    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.ktor.client.content.negotiation)
    testImplementation(libs.kotlinx.coroutines.test)
}

/** Copies the web app into the server's resources, so the laptop can serve it offline. */
val bundleWebApp by tasks.registering(Sync::class) {
    from(webApp)
    into(layout.buildDirectory.dir("generated/webApp/web"))
}

sourceSets.main {
    resources.srcDir(bundleWebApp.map { it.destinationDir.parentFile })
}
