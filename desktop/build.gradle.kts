// SPDX-License-Identifier: GPL-3.0-or-later
// Development tool only (Hot Reload). Never shipped.
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose.hotReload)
}

kotlin {
    jvmToolchain(21)
    compilerOptions { jvmTarget = JvmTarget.JVM_21 }
}

dependencies {
    implementation(project(":core"))
    implementation(project(":ui"))
    implementation(libs.compose.ui)
}

compose.desktop {
    application {
        mainClass = "de.rholab.stoerspiel.desktop.MainKt"
    }
}
