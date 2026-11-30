package io.github.lamba92.gradle.plugins.packaging

import kotlinx.serialization.Serializable
import nl.adaptivity.xmlutil.serialization.XmlElement
import nl.adaptivity.xmlutil.serialization.XmlSerialName
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.io.path.createDirectories
import kotlin.io.path.div
import kotlin.io.path.exists
import kotlin.io.path.inputStream
import kotlin.io.path.outputStream
import kotlin.io.path.writeText

const val APPX_FOUNDATION_NS = "http://schemas.microsoft.com/appx/manifest/foundation/windows10"
const val APPX_UAP_NS = "http://schemas.microsoft.com/appx/manifest/uap/windows10"
const val APPX_RESCAP_NS = "http://schemas.microsoft.com/appx/manifest/foundation/windows10/restrictedcapabilities"

@Serializable
@XmlSerialName("Package", APPX_FOUNDATION_NS, "")
data class AppxPackage(
    @XmlSerialName("IgnorableNamespaces", "", "")
    val ignorableNamespaces: String = "uap rescap",
    @XmlElement(true)
    @XmlSerialName("Identity", APPX_FOUNDATION_NS, "")
    val identity: AppxIdentity,
    @XmlElement(true)
    @XmlSerialName("Properties", APPX_FOUNDATION_NS, "")
    val properties: AppxProperties,
    @XmlElement(true)
    @XmlSerialName("Dependencies", APPX_FOUNDATION_NS, "")
    val dependencies: AppxDependencies,
    @XmlElement(true)
    @XmlSerialName("Resources", APPX_FOUNDATION_NS, "")
    val resources: AppxResources,
    @XmlElement(true)
    @XmlSerialName("Applications", APPX_FOUNDATION_NS, "")
    val applications: AppxApplications,
    @XmlElement(true)
    @XmlSerialName("Capabilities", APPX_FOUNDATION_NS, "")
    val capabilities: AppxCapabilities,
)

@Serializable
@XmlSerialName("Identity", APPX_FOUNDATION_NS, "")
data class AppxIdentity(
    val Name: String,
    val Publisher: String,
    val Version: String,
    val ProcessorArchitecture: String = "x64",
)

@Serializable
@XmlSerialName("Properties", APPX_FOUNDATION_NS, "")
data class AppxProperties(
    @XmlElement(true)
    @XmlSerialName("DisplayName", APPX_FOUNDATION_NS, "")
    val displayName: String,
    @XmlElement(true)
    @XmlSerialName("PublisherDisplayName", APPX_FOUNDATION_NS, "")
    val publisherDisplayName: String,
    @XmlElement(true)
    @XmlSerialName("Logo", APPX_FOUNDATION_NS, "")
    val logo: String = "Assets\\StoreLogo.png",
)

@Serializable
@XmlSerialName("Dependencies", APPX_FOUNDATION_NS, "")
data class AppxDependencies(
    @XmlElement(true)
    @XmlSerialName("TargetDeviceFamily", APPX_FOUNDATION_NS, "")
    val targetDeviceFamily: AppxTargetDeviceFamily = AppxTargetDeviceFamily(),
)

@Serializable
@XmlSerialName("TargetDeviceFamily", APPX_FOUNDATION_NS, "")
data class AppxTargetDeviceFamily(
    val Name: String = "Windows.Desktop",
    val MinVersion: String = "10.0.17763.0",
    val MaxVersionTested: String = "10.0.22621.0",
)

@Serializable
@XmlSerialName("Resources", APPX_FOUNDATION_NS, "")
data class AppxResources(
    @XmlElement(true)
    @XmlSerialName("Resource", APPX_FOUNDATION_NS, "")
    val resources: List<AppxResource> = listOf(AppxResource()),
)

@Serializable
@XmlSerialName("Resource", APPX_FOUNDATION_NS, "")
data class AppxResource(
    val Language: String = "en",
)

@Serializable
@XmlSerialName("Applications", APPX_FOUNDATION_NS, "")
data class AppxApplications(
    @XmlElement(true)
    @XmlSerialName("Application", APPX_FOUNDATION_NS, "")
    val application: AppxApplication,
)

@Serializable
@XmlSerialName("Application", APPX_FOUNDATION_NS, "")
data class AppxApplication(
    val Id: String,
    val Executable: String,
    val EntryPoint: String = "Windows.FullTrustApplication",
    @XmlElement(true)
    @XmlSerialName("VisualElements", APPX_UAP_NS, "uap")
    val visualElements: AppxVisualElements,
)

@Serializable
@XmlSerialName("VisualElements", APPX_UAP_NS, "uap")
data class AppxVisualElements(
    val DisplayName: String,
    val Description: String,
    val BackgroundColor: String = "transparent",
    val Square150x150Logo: String = "Assets\\Square150x150Logo.png",
    val Square44x44Logo: String = "Assets\\Square44x44Logo.png",
    @XmlElement(true)
    @XmlSerialName("DefaultTile", APPX_UAP_NS, "uap")
    val defaultTile: AppxDefaultTile = AppxDefaultTile(),
)

@Serializable
@XmlSerialName("DefaultTile", APPX_UAP_NS, "uap")
data class AppxDefaultTile(
    val Wide310x150Logo: String = "Assets\\Wide310x150Logo.png",
)

@Serializable
@XmlSerialName("Capabilities", APPX_FOUNDATION_NS, "")
data class AppxCapabilities(
    @XmlElement(true)
    @XmlSerialName("Capability", APPX_RESCAP_NS, "rescap")
    val capability: AppxCapability = AppxCapability(),
)

@Serializable
@XmlSerialName("Capability", APPX_RESCAP_NS, "rescap")
data class AppxCapability(
    val Name: String = "runFullTrust",
)

fun generateMsixFiles(
    metadata: AppMetadata,
    outputDir: Path,
    icon512File: Path?,
    version: String,
) {
    val msixDir = (outputDir / "msix").createDirectories()
    val msixFile = msixDir / "AppxManifest.xml"
    msixFile.writeText(generateAppxManifest(metadata, version))
    generateMsixAssets(icon512File, msixDir)
}

fun toMsixVersion(version: String): String {
    val clean = version.removePrefix("v").substringBefore("-")
    val parts = clean.split(".").mapNotNull { it.trim().toIntOrNull() }
    if (parts.isEmpty()) return "1.0.0.0"

    if (parts.size >= 4 && parts[0] >= 2000) {
        // Microsoft Store requires a 0 revision (Major.Minor.Build.0) and components in 0..65535.
        // Map CalVer YYYY.MM.DD.HHMM -> YYYY.MM.minuteOfMonth.0 so versions remain strictly monotonic.
        val major = parts[0].coerceIn(1, 65535)
        val minor = parts[1].coerceIn(0, 65535)
        val day = parts[2]
        val hhmm = parts[3]
        val build =
            if (day in 1..31 && hhmm in 0..2359 && (hhmm % 100) < 60) {
                (day - 1) * 1440 + (hhmm / 100) * 60 + (hhmm % 100)
            } else {
                day.coerceIn(0, 65535)
            }
        return "$major.$minor.$build.0"
    }

    val major = parts.getOrElse(0) { 1 }.coerceIn(1, 65535)
    val minor = parts.getOrElse(1) { 0 }.coerceIn(0, 65535)
    val build = parts.getOrElse(2) { 0 }.coerceIn(0, 65535)
    return "$major.$minor.$build.0"
}

fun generateAppxManifest(
    metadata: AppMetadata,
    version: String,
): String {
    val fourPartVersion = toMsixVersion(version)
    val languages = metadata.msix.languages.ifEmpty { listOf("en") }
    val appId = metadata.name.filter { it.isLetterOrDigit() || it == '.' || it == '_' }.ifBlank { "App" }

    val pkg =
        AppxPackage(
            identity =
                AppxIdentity(
                    Name = metadata.msix.identityName,
                    Publisher = metadata.msix.publisher,
                    Version = fourPartVersion,
                    ProcessorArchitecture = "x64",
                ),
            properties =
                AppxProperties(
                    displayName = metadata.name,
                    publisherDisplayName = metadata.msix.publisherDisplayName,
                    logo = "Assets\\StoreLogo.png",
                ),
            dependencies = AppxDependencies(),
            resources = AppxResources(resources = languages.map { AppxResource(Language = it) }),
            applications =
                AppxApplications(
                    application =
                        AppxApplication(
                            Id = appId,
                            Executable = "${metadata.executable}.exe",
                            visualElements =
                                AppxVisualElements(
                                    DisplayName = metadata.name,
                                    Description = metadata.summary,
                                    Square150x150Logo = "Assets\\Square150x150Logo.png",
                                    Square44x44Logo = "Assets\\Square44x44Logo.png",
                                    defaultTile = AppxDefaultTile(Wide310x150Logo = "Assets\\Wide310x150Logo.png"),
                                ),
                        ),
                ),
            capabilities = AppxCapabilities(),
        )

    val rawXml = xmlSerializer.encodeToString(AppxPackage.serializer(), pkg)
    val fixedXml =
        rawXml.replaceFirst(
            "<Package ",
            "<Package xmlns:uap=\"$APPX_UAP_NS\" xmlns:rescap=\"$APPX_RESCAP_NS\" ",
        )
    return "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n$fixedXml\n"
}

fun generateMsixAssets(
    icon512File: Path?,
    msixDir: Path,
) {
    val iconSrc = icon512File ?: return
    if (!iconSrc.exists()) return
    val assetsDir = (msixDir / "Assets").createDirectories()
    val srcImage = iconSrc.inputStream().use { ImageIO.read(it) } ?: return

    fun downscaleStepwise(
        image: BufferedImage,
        targetW: Int,
        targetH: Int,
    ): BufferedImage {
        var current = image
        while (current.width / 2 >= targetW && current.height / 2 >= targetH) {
            val nextW = (current.width / 2).coerceAtLeast(targetW)
            val nextH = (current.height / 2).coerceAtLeast(targetH)
            val step = BufferedImage(nextW, nextH, BufferedImage.TYPE_INT_ARGB)
            val g = step.createGraphics()
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.drawImage(current, 0, 0, nextW, nextH, null)
            g.dispose()
            current = step
        }
        if (current.width == targetW && current.height == targetH) {
            return current
        }
        val finalImg = BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_ARGB)
        val g = finalImg.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.drawImage(current, 0, 0, targetW, targetH, null)
        g.dispose()
        return finalImg
    }

    fun saveHighRes(
        canvasW: Int,
        canvasH: Int,
        fileName: String,
    ) {
        val scale = minOf(canvasW.toDouble() / srcImage.width, canvasH.toDouble() / srcImage.height)
        val fittedW = (srcImage.width * scale).toInt().coerceAtLeast(1)
        val fittedH = (srcImage.height * scale).toInt().coerceAtLeast(1)
        val resized = downscaleStepwise(srcImage, fittedW, fittedH)
        val outImage =
            if (fittedW == canvasW && fittedH == canvasH) {
                resized
            } else {
                BufferedImage(canvasW, canvasH, BufferedImage.TYPE_INT_ARGB).also { canvas ->
                    val g = canvas.createGraphics()
                    g.drawImage(resized, (canvasW - fittedW) / 2, (canvasH - fittedH) / 2, null)
                    g.dispose()
                }
            }
        (assetsDir / fileName).outputStream().use { out ->
            ImageIO.write(outImage, "png", out)
        }
    }

    saveHighRes(200, 200, "StoreLogo.png")
    saveHighRes(512, 512, "Square150x150Logo.png")
    saveHighRes(256, 256, "Square44x44Logo.png")
    saveHighRes(620, 300, "Wide310x150Logo.png")
}
