import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName.set("fieldnote")
        browser {
            commonWebpackConfig {
                outputFileName = "fieldnote.js"
            }
        }
        binaries.executable()
    }

    sourceSets {
        wasmJsMain.dependencies {
            implementation(projects.ui)
        }
    }
}

/** The production web bundle, consumed by :server to serve it from the laptop. */
val webDistribution: Configuration by configurations.creating {
    isCanBeConsumed = true
    isCanBeResolved = false
}

artifacts {
    add(webDistribution.name, layout.buildDirectory.dir("dist/wasmJs/productionExecutable")) {
        builtBy("wasmJsBrowserDistribution")
    }
}
