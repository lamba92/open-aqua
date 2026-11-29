import io.github.lamba92.gradle.plugins.packaging.GeneratePackagingFilesTask
import io.github.lamba92.gradle.plugins.packaging.InstallAppImageTask
import io.github.lamba92.gradle.plugins.packaging.PackageAppImageTask
import io.github.lamba92.gradle.plugins.packaging.PackageMsiTask
import io.github.lamba92.gradle.plugins.packaging.PackageMsixTask
import io.github.lamba92.gradle.plugins.packaging.PublishReleaseArtifactsTask
import io.github.lamba92.gradle.plugins.platform.Arch
import io.github.lamba92.gradle.plugins.platform.Os
import io.github.lamba92.gradle.plugins.platform.toOsAndArch
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.model.ObjectFactory
import org.gradle.api.tasks.bundling.Compression
import org.gradle.api.tasks.bundling.Tar
import org.gradle.api.tasks.bundling.Zip
import org.gradle.internal.os.OperatingSystem
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.Executable
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.konan.target.KonanTarget
import javax.inject.Inject

abstract class OpenAquaPackagingExtension
    @Inject
    constructor(
        objects: ObjectFactory,
    ) {
        val metadataFile: RegularFileProperty = objects.fileProperty()
        val icon512: RegularFileProperty = objects.fileProperty()
        val icon192: RegularFileProperty = objects.fileProperty()
        val iconSvg: RegularFileProperty = objects.fileProperty()
        val iconIco: RegularFileProperty = objects.fileProperty()
        val releasesDir: DirectoryProperty = objects.directoryProperty()
    }

val packagingExtension = extensions.create<OpenAquaPackagingExtension>("openAquaPackaging")
packagingExtension.metadataFile.convention(layout.projectDirectory.file("packaging/metadata.json"))
packagingExtension.icon512.convention(layout.projectDirectory.file("src/commonMain/composeResources/drawable/ic_app_icon.png"))
packagingExtension.releasesDir.convention(layout.buildDirectory.dir("releases"))

val releasePackageVersion =
    provider {
        project.version
            .toString()
            .removePrefix("v")
            .substringBefore("-")
    }

val release =
    tasks.register("release") {
        group = "distribution"
        description = "Publishes all built desktop release packages to build/releases"
    }

val generatePackagingFiles =
    tasks.register("generatePackagingFiles") {
        group = "distribution"
        description = "Generates packaging descriptor files for the current host platform"
    }

val packageReleaseAppImage =
    tasks.register("packageReleaseAppImage") {
        group = "distribution"
        description = "Packages the release AppImage for the current Linux architecture"
    }

val installReleaseAppImage =
    tasks.register("installReleaseAppImage") {
        group = "distribution"
        description = "Installs the release AppImage and desktop entry into ~/.local for the current user"
    }

val packageReleaseMsix =
    tasks.register("packageReleaseMsix") {
        group = "distribution"
        description = "Packages the Windows release distribution into a .msix package"
    }

val packageReleaseMsi =
    tasks.register("packageReleaseMsi") {
        group = "distribution"
        description = "Packages the Windows release distribution into a .msi installer"
    }

// Common generated packaging dir for CI scripts compatibility
val commonGeneratedPackagingDir = layout.buildDirectory.dir("generated/packaging")

plugins.withId("org.jetbrains.kotlin.multiplatform") {
    extensions.configure<KotlinMultiplatformExtension> {
        targets.withType<KotlinNativeTarget>().all {
            val (os, arch) =
                when (konanTarget) {
                    KonanTarget.LINUX_X64,
                    KonanTarget.LINUX_ARM64,
                    KonanTarget.MINGW_X64,
                    -> konanTarget.toOsAndArch()

                    else -> return@all
                }

            val targetName = name
            val capitalizedTarget = targetName.replaceFirstChar { it.uppercase() }
            val archSuffix = arch.name

            binaries
                .withType<Executable>()
                .matching { it.name == "releaseExecutable" }
                .all {
                    val releaseExecutable = this

                    when (os) {
                        Os.LINUX -> {
                            val distributableDir = layout.buildDirectory.dir("distributions/$targetName/open-aqua")

                            val prepareDistributable =
                                tasks.register<Sync>("prepareDistributable$capitalizedTarget") {
                                    group = "distribution"
                                    description = "Prepares unpacked release application directory for $targetName"
                                    into(distributableDir)
                                    into("bin") {
                                        from(releaseExecutable.linkTaskProvider.flatMap { it.outputFile }) {
                                            rename { "open-aqua" }
                                            filePermissions { unix("rwxr-xr-x") }
                                        }
                                        from(layout.buildDirectory.dir("bin/$targetName/releaseExecutable")) {
                                            include("data.kres", "icudtl.dat")
                                        }
                                    }
                                    dependsOn(releaseExecutable.linkTaskProvider)
                                    dependsOn("packageReleaseComposeResources$capitalizedTarget")
                                    dependsOn(
                                        tasks.matching {
                                            it.name.startsWith("provisionSkiko") && it.name.endsWith("Release$capitalizedTarget")
                                        },
                                    )
                                }

                            val packageTarGz =
                                tasks.register<Tar>("packageReleaseTarGz$capitalizedTarget") {
                                    group = "distribution"
                                    description = "Packages the release distributable into a tar.gz archive for $targetName"
                                    archiveBaseName = "open-aqua"
                                    archiveVersion = releasePackageVersion
                                    archiveClassifier = "linux-$archSuffix"
                                    archiveExtension = "tar.gz"
                                    compression = Compression.GZIP
                                    destinationDirectory = layout.buildDirectory.dir("distributions/archives")
                                    into("open-aqua") {
                                        from(prepareDistributable)
                                        filesMatching("bin/open-aqua") {
                                            permissions {
                                                unix("rwxr-xr-x")
                                            }
                                        }
                                    }
                                }

                            val genPackaging =
                                tasks.register<GeneratePackagingFilesTask>("generatePackagingFiles$capitalizedTarget") {
                                    metadataFile.convention(packagingExtension.metadataFile)
                                    icon512.convention(packagingExtension.icon512)
                                    version = releasePackageVersion
                                    targetOs = Os.LINUX
                                    tarballArchive = packageTarGz.flatMap { it.archiveFile }
                                    outputDir = commonGeneratedPackagingDir
                                    dependsOn(packageTarGz)
                                }

                            val packageAppImageTask =
                                tasks.register<PackageAppImageTask>("packageReleaseAppImage$capitalizedTarget") {
                                    dependsOn(prepareDistributable)
                                    dependsOn(genPackaging)
                                    targetArch = arch
                                    appDistributable = distributableDir
                                    packagingDir = genPackaging.flatMap { it.outputDir }.map { it.dir("appimage") }
                                    icon512.convention(packagingExtension.icon512)
                                    icon192.convention(packagingExtension.icon192)
                                    iconSvg.convention(packagingExtension.iconSvg)
                                    outputAppImage =
                                        layout.buildDirectory.file(
                                            releasePackageVersion.map { ver ->
                                                "binaries/appimage/$archSuffix/open-aqua-$ver-linux-$archSuffix.AppImage"
                                            },
                                        )
                                    appimagetoolDir = layout.buildDirectory.dir("tmp/appimage/tool/$archSuffix")
                                }

                            val installAppImageTask =
                                tasks.register<InstallAppImageTask>("installReleaseAppImage$capitalizedTarget") {
                                    dependsOn(packageAppImageTask)
                                    appImageFile = packageAppImageTask.flatMap { it.outputAppImage }
                                    desktopFile =
                                        genPackaging.flatMap { it.outputDir }.map { it.file("appimage/open-aqua.desktop") }
                                    icon512.convention(packagingExtension.icon512)
                                    iconSvg.convention(packagingExtension.iconSvg)
                                }

                            val releaseTarget =
                                tasks.register<PublishReleaseArtifactsTask>("release$capitalizedTarget") {
                                    group = "distribution"
                                    description = "Publishes desktop packages for $targetName to build/releases"
                                    releaseFiles.from(packageTarGz.flatMap { it.archiveFile })
                                    if (OperatingSystem.current().isLinux && Arch.current() == arch) {
                                        releaseFiles.from(packageAppImageTask.flatMap { it.outputAppImage })
                                    }
                                    destinationDir.convention(packagingExtension.releasesDir)
                                }

                            if (OperatingSystem.current().isLinux && Arch.current() == arch) {
                                generatePackagingFiles.configure { dependsOn(genPackaging) }
                                packageReleaseAppImage.configure { dependsOn(packageAppImageTask) }
                                installReleaseAppImage.configure { dependsOn(installAppImageTask) }
                                release.configure { dependsOn(releaseTarget) }
                            }
                        }

                        Os.WINDOWS -> {
                            val prepareDistributableMingw =
                                tasks.register<Sync>("prepareDistributable$capitalizedTarget") {
                                    group = "distribution"
                                    description = "Prepares unpacked release application directory for $targetName"
                                    into(layout.buildDirectory.dir("distributions/$targetName/open-aqua"))
                                    from(releaseExecutable.linkTaskProvider.flatMap { it.outputFile }) {
                                        rename { "open-aqua.exe" }
                                    }
                                    from(layout.buildDirectory.dir("bin/$targetName/releaseExecutable")) {
                                        include("data.kres", "icudtl.dat", "*.dll")
                                    }
                                    dependsOn(releaseExecutable.linkTaskProvider)
                                    dependsOn(tasks.matching { it.name == "provisionLibhwmonDllReleaseExecutable" })
                                    dependsOn(
                                        tasks.matching {
                                            it.name.startsWith("provisionSkiko") && it.name.endsWith("Release$capitalizedTarget")
                                        },
                                    )
                                    dependsOn("packageReleaseComposeResources$capitalizedTarget")
                                }

                            val packageZip =
                                tasks.register<Zip>("packageReleaseZip$capitalizedTarget") {
                                    group = "distribution"
                                    description = "Packages the release distributable into a zip archive for $targetName"
                                    archiveBaseName = "open-aqua"
                                    archiveVersion = releasePackageVersion
                                    archiveClassifier = "windows-$archSuffix"
                                    destinationDirectory = layout.buildDirectory.dir("distributions/archives")
                                    into("open-aqua") {
                                        from(prepareDistributableMingw)
                                    }
                                }

                            val genPackagingMingw =
                                tasks.register<GeneratePackagingFilesTask>("generatePackagingFiles$capitalizedTarget") {
                                    metadataFile.convention(packagingExtension.metadataFile)
                                    icon512.convention(packagingExtension.icon512)
                                    version = releasePackageVersion
                                    targetOs = Os.WINDOWS
                                    outputDir = commonGeneratedPackagingDir
                                }

                            val packageMsixTask =
                                tasks.register<PackageMsixTask>("packageReleaseMsix$capitalizedTarget") {
                                    dependsOn(packageZip)
                                    dependsOn(genPackagingMingw)
                                    zipArchive = packageZip.flatMap { it.archiveFile }
                                    packagingDir = genPackagingMingw.flatMap { it.outputDir }.map { it.dir("msix") }
                                    outputMsix =
                                        layout.buildDirectory.file(
                                            releasePackageVersion.map { ver ->
                                                "binaries/msix/open-aqua-$ver-windows-$archSuffix.msix"
                                            },
                                        )
                                }

                            val packageMsiTask =
                                tasks.register<PackageMsiTask>("packageReleaseMsi$capitalizedTarget") {
                                    dependsOn(prepareDistributableMingw)
                                    metadataFile.convention(packagingExtension.metadataFile)
                                    version = releasePackageVersion
                                    appDistributable = layout.buildDirectory.dir("distributions/$targetName/open-aqua")
                                    iconIco.convention(packagingExtension.iconIco)
                                    outputMsi =
                                        layout.buildDirectory.file(
                                            releasePackageVersion.map { ver ->
                                                "binaries/msi/open-aqua-$ver-windows-$archSuffix.msi"
                                            },
                                        )
                                    wixToolDir = layout.buildDirectory.dir("tmp/wix/tool/$archSuffix")
                                }

                            val releaseMingw =
                                tasks.register<PublishReleaseArtifactsTask>("release$capitalizedTarget") {
                                    group = "distribution"
                                    description = "Publishes desktop packages for $targetName to build/releases"
                                    releaseFiles.from(packageZip.flatMap { it.archiveFile })
                                    if (OperatingSystem.current().isWindows) {
                                        releaseFiles.from(packageMsixTask.flatMap { it.outputMsix })
                                        releaseFiles.from(packageMsiTask.flatMap { it.outputMsi })
                                    }
                                    destinationDir.convention(packagingExtension.releasesDir)
                                }

                            if (OperatingSystem.current().isWindows) {
                                generatePackagingFiles.configure { dependsOn(genPackagingMingw) }
                                packageReleaseMsix.configure { dependsOn(packageMsixTask) }
                                packageReleaseMsi.configure { dependsOn(packageMsiTask) }
                                release.configure { dependsOn(releaseMingw) }
                            }
                        }

                        Os.MACOS -> {}
                    }
                }
        }
    }
}
