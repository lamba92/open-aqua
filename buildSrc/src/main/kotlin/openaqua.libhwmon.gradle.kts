import org.gradle.accessors.dm.LibrariesForLibs
import org.gradle.api.attributes.Attribute
import org.gradle.api.attributes.Category
import org.gradle.api.attributes.Usage
import org.gradle.nativeplatform.MachineArchitecture
import org.gradle.nativeplatform.OperatingSystemFamily
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.Executable
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.TestExecutable
import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeTest
import org.jetbrains.kotlin.konan.target.KonanTarget

val libs = extensions.getByType<LibrariesForLibs>()

val libhwmonMingwX64NativeBinaries =
    configurations.create("libhwmonMingwX64NativeBinaries") {
        isCanBeConsumed = false
        isCanBeResolved = true
        isTransitive = false
        attributes {
            attribute(Usage.USAGE_ATTRIBUTE, objects.named("native-binary"))
            attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category.LIBRARY))
            attribute(
                OperatingSystemFamily.OPERATING_SYSTEM_ATTRIBUTE,
                objects.named(OperatingSystemFamily.WINDOWS),
            )
            attribute(
                MachineArchitecture.ARCHITECTURE_ATTRIBUTE,
                objects.named(MachineArchitecture.X86_64),
            )
            attribute(Attribute.of("io.github.lamba92.native.linkage", String::class.java), "shared")
        }
    }

dependencies.add(libhwmonMingwX64NativeBinaries.name, libs.libhwmon.kotlin.api)

val libhwmonStagedDir = layout.buildDirectory.dir("native-libs/libhwmon/mingwX64")
val stageLibhwmonMingwX64 =
    tasks.register<Sync>("stageLibhwmonMingwX64") {
        from(libhwmonMingwX64NativeBinaries)
        into(libhwmonStagedDir)
        rename { fileName ->
            when {
                fileName.endsWith(".dll", ignoreCase = true) -> "libhwmon.dll"
                fileName.endsWith(".lib", ignoreCase = true) -> "libhwmon.lib"
                else -> fileName
            }
        }
    }

val stagedLibhwmonLib = libhwmonStagedDir.map { it.file("libhwmon.lib") }
val stagedLibhwmonDll = libhwmonStagedDir.map { it.file("libhwmon.dll") }

plugins.withId("org.jetbrains.kotlin.multiplatform") {
    extensions.configure<KotlinMultiplatformExtension> {
        targets
            .withType<KotlinNativeTarget>()
            .matching { it.konanTarget == KonanTarget.MINGW_X64 }
            .all {
                val targetName = name
                binaries.all {
                    val binary = this
                    val capitalizedBinaryName = binary.name.replaceFirstChar { it.uppercase() }

                    binary.linkerOpts(stagedLibhwmonLib.get().asFile.absolutePath)
                    binary.linkTaskProvider.configure {
                        dependsOn(stageLibhwmonMingwX64)
                        inputs.file(stagedLibhwmonLib)
                    }

                    val provisionDll =
                        tasks.register<Copy>("provisionLibhwmonDll$capitalizedBinaryName") {
                            dependsOn(stageLibhwmonMingwX64)
                            from(stagedLibhwmonDll)
                            into(binary.outputDirectoryProperty)
                        }

                    binary.linkTaskProvider.configure {
                        finalizedBy(provisionDll)
                    }

                    if (binary is Executable) {
                        binary.runTaskProvider?.configure {
                            dependsOn(provisionDll)
                        }
                    }

                    if (binary is TestExecutable) {
                        tasks
                            .withType<KotlinNativeTest>()
                            .matching { it.name == "${targetName}Test" }
                            .configureEach {
                                dependsOn(provisionDll)
                            }
                    }
                }
            }
    }
}
