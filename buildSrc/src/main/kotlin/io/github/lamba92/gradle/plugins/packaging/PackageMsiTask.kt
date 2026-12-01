package io.github.lamba92.gradle.plugins.packaging

import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.URI
import java.util.zip.ZipInputStream
import javax.inject.Inject

abstract class PackageMsiTask
    @Inject
    constructor(
        private val execOperations: ExecOperations,
    ) : DefaultTask() {
        init {
            group = "distribution"
            description = "Packages the Windows release distribution into a .msi installer using WiX Toolset"
        }

        @get:InputFile
        abstract val metadataFile: RegularFileProperty

        @get:Input
        abstract val version: Property<String>

        @get:InputDirectory
        abstract val appDistributable: DirectoryProperty

        @get:InputFile
        @get:Optional
        abstract val iconIco: RegularFileProperty

        @get:OutputFile
        abstract val outputMsi: RegularFileProperty

        @get:Internal
        abstract val wixToolDir: DirectoryProperty

        @TaskAction
        fun packageMsi() {
            val meta = jsonSerializer.decodeFromString<AppMetadata>(metadataFile.get().asFile.readText())
            val distributableDir = appDistributable.get().asFile
            val icoFile = iconIco.orNull?.asFile
            val wixBinDir = resolveWixBinariesDir()

            val candleExe = File(wixBinDir, "candle.exe")
            val lightExe = File(wixBinDir, "light.exe")
            logger.lifecycle("Using WiX Toolset from: ${wixBinDir.absolutePath}")

            val workDir =
                temporaryDir.resolve("msi-build").apply {
                    deleteRecursively()
                    mkdirs()
                }
            val wxsFile = File(workDir, "${meta.executable}.wxs")
            val wixObjFile = File(workDir, "${meta.executable}.wixobj")
            val licenseRtfFile = File(workDir, "license.rtf")

            wxsFile.writeText(
                generateWixSource(
                    metadata = meta,
                    version = version.get(),
                    appDistributableDir = distributableDir,
                    iconIcoFile = icoFile,
                    licenseRtfFile = licenseRtfFile,
                ),
            )

            runWixTool(
                executable = candleExe,
                args =
                    listOf(
                        "-nologo",
                        "-arch",
                        "x64",
                        "-ext",
                        "WixUIExtension",
                        "-ext",
                        "WixUtilExtension",
                        "-out",
                        wixObjFile.absolutePath,
                        wxsFile.absolutePath,
                    ),
                toolName = "candle.exe",
            )

            val finalMsi = outputMsi.get().asFile
            finalMsi.parentFile.mkdirs()
            finalMsi.delete()

            runWixTool(
                executable = lightExe,
                args =
                    listOf(
                        "-nologo",
                        "-ext",
                        "WixUIExtension",
                        "-ext",
                        "WixUtilExtension",
                        "-out",
                        finalMsi.absolutePath,
                        wixObjFile.absolutePath,
                    ),
                toolName = "light.exe",
            )

            logger.lifecycle("MSI installer generated successfully at: ${finalMsi.absolutePath}")
        }

        private fun resolveWixBinariesDir(): File {
            WindowsSdkUtils.findWixBinariesDir()?.let { return it }

            val cachedDir = wixToolDir.get().asFile
            val cachedCandle = File(cachedDir, "candle.exe")
            val cachedLight = File(cachedDir, "light.exe")
            if (cachedCandle.isFile && cachedLight.isFile) {
                return cachedDir
            }

            cachedDir.deleteRecursively()
            cachedDir.mkdirs()

            val wixZip = File(cachedDir.parentFile, "wix314-binaries.zip")
            if (!wixZip.isFile) {
                val url = "https://github.com/wixtoolset/wix3/releases/download/wix3141rtm/wix314-binaries.zip"
                logger.lifecycle("Downloading WiX Toolset v3.14.1 binaries from $url ...")
                URI(url)
                    .toURL()
                    .openStream()
                    .use { input: InputStream ->
                        wixZip.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
            }

            val canonicalDest = cachedDir.canonicalFile
            ZipInputStream(wixZip.inputStream().buffered()).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val outFile = File(cachedDir, entry.name).canonicalFile
                    if (!outFile.path.startsWith(canonicalDest.path + File.separator)) {
                        error("Zip entry outside target directory: ${entry.name}")
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile.mkdirs()
                        outFile.outputStream().use { output ->
                            zip.copyTo(output)
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }

            check(cachedCandle.isFile && cachedLight.isFile) {
                "Failed to extract candle.exe and light.exe into ${cachedDir.absolutePath}"
            }
            return cachedDir
        }

        private fun runWixTool(
            executable: File,
            args: List<String>,
            toolName: String,
        ) {
            val stdoutStream = ByteArrayOutputStream()
            val stderrStream = ByteArrayOutputStream()
            val result =
                execOperations.exec {
                    commandLine(listOf(executable.absolutePath) + args)
                    standardOutput = stdoutStream
                    errorOutput = stderrStream
                    isIgnoreExitValue = true
                }
            val outputText =
                buildString {
                    val out = stdoutStream.toString().trim()
                    val err = stderrStream.toString().trim()
                    if (out.isNotEmpty()) append(out)
                    if (err.isNotEmpty()) {
                        if (isNotEmpty()) appendLine()
                        append(err)
                    }
                }
            if (outputText.isNotEmpty()) {
                logger.lifecycle("$toolName output:\n$outputText")
            }
            if (result.exitValue != 0) {
                error("$toolName failed with exit code ${result.exitValue}:\n$outputText")
            }
        }
    }
