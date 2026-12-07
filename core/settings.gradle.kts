// Lets the pure-Kotlin core be built and tested on its own (no Android SDK needed):
//   ./gradlew -p core test
// When the whole project is built from the root, this file is ignored.
pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
    plugins {
        kotlin("jvm") version "2.1.21"
    }
}
dependencyResolutionManagement {
    repositories { mavenCentral() }
}
rootProject.name = "core"
