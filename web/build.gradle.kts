import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

// The same deck for a browser. Control Deck Link serves the result from web/build/deck.
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}
kotlin {
    js {
        outputModuleName = "deck"
        browser()
        binaries.executable()
    }
    @OptIn(ExperimentalWasmDsl::class) wasmJs {
        outputModuleName = "deck"
        browser()
        binaries.executable()
    }
    sourceSets.webMain {
        kotlin.srcDir("../shared/kotlin")
        dependencies {
            implementation(project(":proto"))
            implementation("org.jetbrains.compose.ui:ui:1.13.0")
            implementation("org.jetbrains.compose.foundation:foundation:1.13.0")
            implementation("org.jetbrains.compose.animation:animation:1.13.0")
            implementation("org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
            implementation("org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
            implementation("org.jetbrains.kotlinx:kotlinx-browser:0.6.1")
        }
    }
}

// Wasm for current browsers, plain JavaScript for older iPads, and the fonts of the tablet app.
tasks.register<Sync>("deck") {
    group = "build"
    description = "Puts the page that Control Deck Link serves into web/build/deck"
    from(tasks.named("composeCompatibilityBrowserDistribution")) {
        // The bundles carry their own copy of the drawing engine under a hashed name.
        exclude("**/*.map", "**/*.LICENSE.txt", "**/*.mjs", "**/skiko.wasm")
    }
    from("../app/src/main/res/font") { into("fonts") }
    from("fonts") { into("fonts") }
    into(layout.buildDirectory.dir("deck"))
}
