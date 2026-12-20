import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// RSI's telemetry messages as Kotlin classes, for the tablet app (jvm) and the browser (js, wasmJs).
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.squareup.wire")
}
kotlin {
    jvm { compilerOptions { jvmTarget = JvmTarget.JVM_17 } }
    js { browser() }
    @OptIn(ExperimentalWasmDsl::class) wasmJs { browser() }
    sourceSets.commonMain.dependencies { api("com.squareup.wire:wire-runtime:7.2.2") }
}
wire {
    sourcePath { srcDir("src/commonMain/proto") }
    kotlin { rpcRole = "none" }
}
