import io.github.lamba92.gradle.plugins.KotlinNativeLinkService
import io.github.lamba92.gradle.plugins.platform.Arch
import io.github.lamba92.gradle.plugins.platform.Os
import org.gradle.accessors.dm.LibrariesForLibs
import org.jetbrains.kotlin.gradle.plugin.mpp.Executable
import org.jetbrains.kotlin.gradle.tasks.KotlinNativeLink
import org.jetbrains.kotlin.konan.target.KonanTarget

plugins {
    id("openaqua.convention.multiplatform")
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    id("com.bitsycore.compose-desktop-native.bridge")
    id("openaqua.libhwmon")
}

val composeNativeVersion =
    extensions
        .getByType<LibrariesForLibs>()
        .versions.compose.desktop.native
        .get()
val composeNativeBridgeModules =
    mapOf(
        "org.jetbrains.compose.ui:ui" to "com.bitsycore.compose.ui:ui",
        "org.jetbrains.compose.ui:ui-graphics" to "com.bitsycore.compose.ui:ui-graphics",
        "org.jetbrains.compose.ui:ui-text" to "com.bitsycore.compose.ui:ui-text",
        "org.jetbrains.compose.ui:ui-skiko" to "com.bitsycore.compose.ui:ui-skiko",
        "org.jetbrains.compose.ui:ui-unit" to "com.bitsycore.compose.ui:ui-unit",
        "org.jetbrains.compose.ui:ui-geometry" to "com.bitsycore.compose.ui:ui-geometry",
        "org.jetbrains.compose.ui:ui-util" to "com.bitsycore.compose.ui:ui-util",
        "org.jetbrains.compose.ui:ui-backhandler" to "com.bitsycore.compose.ui:ui-backhandler",
        "org.jetbrains.compose.ui:ui-tooling-preview" to "com.bitsycore.compose.ui:ui-tooling-preview",
        "org.jetbrains.compose.foundation:foundation" to "com.bitsycore.compose.foundation:foundation",
        "org.jetbrains.compose.foundation:foundation-layout" to "com.bitsycore.compose.foundation:foundation-layout",
        "org.jetbrains.compose.animation:animation" to "com.bitsycore.compose.animation:animation",
        "org.jetbrains.compose.animation:animation-core" to "com.bitsycore.compose.animation:animation-core",
        "org.jetbrains.compose.animation:animation-graphics" to "com.bitsycore.compose.animation:animation-graphics",
        "org.jetbrains.compose.material3:material3" to "com.bitsycore.compose.material3:material3",
        "org.jetbrains.compose.material3:material3-ripple" to "com.bitsycore.compose.material3:material3-ripple",
        "org.jetbrains.compose.material:material-ripple" to "com.bitsycore.compose.material:material-ripple",
        "org.jetbrains.compose.components:components-resources" to "com.bitsycore.compose.components:components-resources",
    )

configurations.configureEach {
    if (
        name.endsWith("DependenciesMetadata", ignoreCase = true) ||
        name.equals("allSourceSetsCompileDependenciesMetadata", ignoreCase = true)
    ) {
        resolutionStrategy.dependencySubstitution {
            composeNativeBridgeModules.forEach { (source, target) ->
                substitute(module(source))
                    .using(module("$target:$composeNativeVersion"))
                    .because("compose-desktop-native.bridge only rewrites target configurations; mirror it for KMP metadata")
            }
        }
    }
}

kotlin {
    linuxX64 {
        binaries.all {
            linkerOpts(
                "-L${System.getProperty("user.home")}/.local/lib",
                "-L/home/linuxbrew/.linuxbrew/lib",
                "-L/usr/lib64",
                "-Wl,--allow-multiple-definition",
            )
        }
    }
    linuxArm64()
    mingwX64 {
        binaries
            .withType<Executable>()
            .configureEach {
                linkerOpts("-Wl,--subsystem,windows")
            }
    }
}

val currentHostOs = Os.current()
val currentHostArch = Arch.current()
val nativeLinkService =
    gradle.sharedServices.registerIfAbsent("kotlinNativeLinkService", KotlinNativeLinkService::class) {
        maxParallelUsages = 1
    }

tasks.withType<KotlinNativeLink>().configureEach {
    usesService(nativeLinkService)
    when (binary.target.konanTarget) {
        KonanTarget.LINUX_X64 -> {
            onlyIf("Requires Linux x64 host libraries to link native desktop binaries") {
                currentHostOs == Os.LINUX && currentHostArch == Arch.X64
            }
        }

        KonanTarget.LINUX_ARM64 -> {
            onlyIf("Requires Linux arm64 host libraries to link native desktop binaries") {
                currentHostOs == Os.LINUX && currentHostArch == Arch.ARM64
            }
        }

        else -> {}
    }
}

compose.desktop {
    native {
        icon {
            light.from(rootProject.file("assets/generated/icon-512.png"))
            exeIcon.from(rootProject.fileTree("assets/generated/windows-icon") { include("*.png") })
        }
    }
}
