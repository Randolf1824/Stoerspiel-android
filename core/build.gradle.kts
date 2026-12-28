// SPDX-License-Identifier: GPL-3.0-or-later
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(21)
    compilerOptions { jvmTarget = JvmTarget.JVM_17 }
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    testImplementation(libs.junit5)
    testImplementation(libs.kotlin.test)
    testRuntimeOnly(libs.junit5.launcher)
}

tasks.test {
    useJUnitPlatform()
}

tasks.test {
    val testdata = rootProject.layout.projectDirectory.dir("../testdata")
    inputs.dir(testdata).withPropertyName("testdata").withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("testdata.dir", testdata.asFile.absolutePath)
}
