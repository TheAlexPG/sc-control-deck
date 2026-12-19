import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.protobuf")
}
android {
    namespace = "app.controldeck"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "app.controldeck"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }
    // Releases are signed with a private key that is not in the repository. Without keystore.properties
    // the build uses your own debug key, which is fine for a tablet of your own.
    val keystore = rootProject.file("keystore.properties")
    if (keystore.exists()) {
        val keys = Properties().apply { keystore.inputStream().use(::load) }
        signingConfigs.create("release") {
            storeFile = file(keys.getProperty("storeFile"))
            storePassword = keys.getProperty("storePassword")
            keyAlias = keys.getProperty("keyAlias")
            keyPassword = keys.getProperty("storePassword")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
protobuf {
    protoc { artifact = "com.google.protobuf:protoc:4.37.1" }
    plugins { create("grpc") { artifact = "io.grpc:protoc-gen-grpc-java:1.86.0" } }
    generateProtoTasks {
        all().configureEach {
            builtins { create("java") { option("lite") } }
            plugins { create("grpc") { option("lite") } }
        }
    }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("io.grpc:grpc-okhttp:1.86.0")
    implementation("io.grpc:grpc-protobuf-lite:1.86.0")
    implementation("io.grpc:grpc-stub:1.86.0")
    implementation("com.google.protobuf:protobuf-javalite:4.37.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
}
