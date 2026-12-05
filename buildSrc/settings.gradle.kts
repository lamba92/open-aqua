@file:Suppress("UnstableApiUsage")

rootProject.name = "buildSrc"

plugins {
    id("dev.panuszewski.typesafe-conventions") version "0.12.2"
}

dependencyResolutionManagement {
    repositories {
        maven("https://maven.bitsycore.com/releases") {
            content { includeGroupAndSubgroups("com.bitsycore") }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
