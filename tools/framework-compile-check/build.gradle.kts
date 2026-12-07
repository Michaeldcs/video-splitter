// Compiles the engine + media code against the real Android 15 framework classes
// (Robolectric's android-all jar from Maven Central), without the Android SDK or Google Maven.
// Usage:  curl -o android-all.jar https://repo.maven.apache.org/maven2/org/robolectric/android-all/15-robolectric-12650502/android-all-15-robolectric-12650502.jar
//         gradle -p tools/framework-compile-check compileKotlin
plugins { kotlin("jvm") version "2.1.21" }
sourceSets { main { kotlin {
    srcDir("../../core/src/main/kotlin")
    srcDir("../../app/src/main/java")
    srcDir("stubs")
    include("com/videosplitter/core/**", "androidx/**")
    listOf("engine/StreamCopyEngine.kt", "engine/AudioExtractEngine.kt", "engine/OverlayRenderer.kt", "engine/ExportSpec.kt",
        "media/VideoInfo.kt", "media/Thumbnails.kt", "media/OutputStore.kt", "media/OverlayImages.kt").forEach { include("com/videosplitter/app/$it") }
} } }
dependencies {
    compileOnly(files("android-all.jar"))
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
    implementation("de.sciss:jump3r:1.0.5")
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
