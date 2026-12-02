package io.github.lamba92.gradle.plugins.packaging

import kotlinx.serialization.Serializable
import nl.adaptivity.xmlutil.serialization.XmlElement
import nl.adaptivity.xmlutil.serialization.XmlSerialName
import nl.adaptivity.xmlutil.serialization.XmlValue
import java.io.File
import java.util.UUID

const val WIX_NS = "http://schemas.microsoft.com/wix/2006/wi"

@Serializable
@XmlSerialName("Wix", WIX_NS, "")
data class WixDocument(
    @XmlElement(true)
    val product: WixProduct,
)

@Serializable
@XmlSerialName("Product", WIX_NS, "")
data class WixProduct(
    @XmlSerialName("Id", "", "")
    val id: String = "*",
    @XmlSerialName("Name", "", "")
    val name: String,
    @XmlSerialName("Language", "", "")
    val language: String = "1033",
    @XmlSerialName("Version", "", "")
    val version: String,
    @XmlSerialName("Manufacturer", "", "")
    val manufacturer: String,
    @XmlSerialName("UpgradeCode", "", "")
    val upgradeCode: String,
    @XmlElement(true)
    val wixPackage: WixPackage,
    @XmlElement(true)
    val majorUpgrade: WixMajorUpgrade,
    @XmlElement(true)
    val mediaTemplate: WixMediaTemplate = WixMediaTemplate(),
    @XmlElement(true)
    val icon: WixIcon? = null,
    @XmlElement(true)
    val properties: List<WixProperty>,
    @XmlElement(true)
    val uiRef: WixUiRef,
    @XmlElement(true)
    val wixVariable: WixVariable,
    @XmlElement(true)
    val rootDirectory: WixDirectory,
    @XmlElement(true)
    val directoryRef: WixDirectoryRef,
    @XmlElement(true)
    val feature: WixFeature,
    @XmlElement(true)
    val setProperty: WixSetProperty,
    @XmlElement(true)
    val customAction: WixCustomAction,
    @XmlElement(true)
    val installExecuteSequence: WixInstallExecuteSequence,
)

@Serializable
@XmlSerialName("Package", WIX_NS, "")
data class WixPackage(
    @XmlSerialName("InstallerVersion", "", "")
    val installerVersion: String = "500",
    @XmlSerialName("Compressed", "", "")
    val compressed: String = "yes",
    @XmlSerialName("InstallScope", "", "")
    val installScope: String = "perMachine",
    @XmlSerialName("Platform", "", "")
    val platform: String = "x64",
    @XmlSerialName("Description", "", "")
    val description: String,
)

@Serializable
@XmlSerialName("MajorUpgrade", WIX_NS, "")
data class WixMajorUpgrade(
    @XmlSerialName("DowngradeErrorMessage", "", "")
    val downgradeErrorMessage: String = "A newer version of [ProductName] is already installed.",
)

@Serializable
@XmlSerialName("MediaTemplate", WIX_NS, "")
data class WixMediaTemplate(
    @XmlSerialName("EmbedCab", "", "")
    val embedCab: String = "yes",
)

@Serializable
@XmlSerialName("Icon", WIX_NS, "")
data class WixIcon(
    @XmlSerialName("Id", "", "")
    val id: String,
    @XmlSerialName("SourceFile", "", "")
    val sourceFile: String,
)

@Serializable
@XmlSerialName("Property", WIX_NS, "")
data class WixProperty(
    @XmlSerialName("Id", "", "")
    val id: String,
    @XmlSerialName("Value", "", "")
    val value: String,
)

@Serializable
@XmlSerialName("UIRef", WIX_NS, "")
data class WixUiRef(
    @XmlSerialName("Id", "", "")
    val id: String,
)

@Serializable
@XmlSerialName("WixVariable", WIX_NS, "")
data class WixVariable(
    @XmlSerialName("Id", "", "")
    val id: String,
    @XmlSerialName("Value", "", "")
    val value: String,
)

@Serializable
@XmlSerialName("Directory", WIX_NS, "")
data class WixDirectory(
    @XmlSerialName("Id", "", "")
    val id: String,
    @XmlSerialName("Name", "", "")
    val name: String? = null,
    @XmlElement(true)
    val components: List<WixComponent> = emptyList(),
    @XmlElement(true)
    val directories: List<WixDirectory> = emptyList(),
)

@Serializable
@XmlSerialName("DirectoryRef", WIX_NS, "")
data class WixDirectoryRef(
    @XmlSerialName("Id", "", "")
    val id: String,
    @XmlElement(true)
    val component: WixComponent,
)

@Serializable
@XmlSerialName("Component", WIX_NS, "")
data class WixComponent(
    @XmlSerialName("Id", "", "")
    val id: String,
    @XmlSerialName("Guid", "", "")
    val guid: String,
    @XmlSerialName("Win64", "", "")
    val win64: String = "yes",
    @XmlElement(true)
    val files: List<WixFile> = emptyList(),
    @XmlElement(true)
    val shortcut: WixShortcut? = null,
    @XmlElement(true)
    val removeFolder: WixRemoveFolder? = null,
    @XmlElement(true)
    val registryValue: WixRegistryValue? = null,
)

@Serializable
@XmlSerialName("File", WIX_NS, "")
data class WixFile(
    @XmlSerialName("Id", "", "")
    val id: String,
    @XmlSerialName("Source", "", "")
    val source: String,
    @XmlSerialName("KeyPath", "", "")
    val keyPath: String = "yes",
)

@Serializable
@XmlSerialName("Shortcut", WIX_NS, "")
data class WixShortcut(
    @XmlSerialName("Id", "", "")
    val id: String,
    @XmlSerialName("Name", "", "")
    val name: String,
    @XmlSerialName("Description", "", "")
    val description: String,
    @XmlSerialName("Target", "", "")
    val target: String,
    @XmlSerialName("WorkingDirectory", "", "")
    val workingDirectory: String,
    @XmlSerialName("Icon", "", "")
    val icon: String? = null,
)

@Serializable
@XmlSerialName("RemoveFolder", WIX_NS, "")
data class WixRemoveFolder(
    @XmlSerialName("Id", "", "")
    val id: String,
    @XmlSerialName("Directory", "", "")
    val directory: String,
    @XmlSerialName("On", "", "")
    val on: String = "uninstall",
)

@Serializable
@XmlSerialName("RegistryValue", WIX_NS, "")
data class WixRegistryValue(
    @XmlSerialName("Root", "", "")
    val root: String,
    @XmlSerialName("Key", "", "")
    val key: String,
    @XmlSerialName("Name", "", "")
    val name: String,
    @XmlSerialName("Type", "", "")
    val type: String,
    @XmlSerialName("Value", "", "")
    val value: String,
    @XmlSerialName("KeyPath", "", "")
    val keyPath: String = "yes",
)

@Serializable
@XmlSerialName("Feature", WIX_NS, "")
data class WixFeature(
    @XmlSerialName("Id", "", "")
    val id: String,
    @XmlSerialName("Title", "", "")
    val title: String,
    @XmlSerialName("Level", "", "")
    val level: String = "1",
    @XmlElement(true)
    val componentRefs: List<WixComponentRef>,
)

@Serializable
@XmlSerialName("ComponentRef", WIX_NS, "")
data class WixComponentRef(
    @XmlSerialName("Id", "", "")
    val id: String,
)

@Serializable
@XmlSerialName("SetProperty", WIX_NS, "")
data class WixSetProperty(
    @XmlSerialName("Id", "", "")
    val id: String,
    @XmlSerialName("Value", "", "")
    val value: String,
    @XmlSerialName("Before", "", "")
    val before: String,
    @XmlSerialName("Sequence", "", "")
    val sequence: String = "execute",
    @XmlValue
    val condition: String,
)

@Serializable
@XmlSerialName("CustomAction", WIX_NS, "")
data class WixCustomAction(
    @XmlSerialName("Id", "", "")
    val id: String,
    @XmlSerialName("BinaryKey", "", "")
    val binaryKey: String,
    @XmlSerialName("DllEntry", "", "")
    val dllEntry: String,
    @XmlSerialName("Execute", "", "")
    val execute: String = "deferred",
    @XmlSerialName("Return", "", "")
    val returnHandling: String = "ignore",
    @XmlSerialName("Impersonate", "", "")
    val impersonate: String = "no",
)

@Serializable
@XmlSerialName("InstallExecuteSequence", WIX_NS, "")
data class WixInstallExecuteSequence(
    @XmlElement(true)
    val custom: WixCustom,
)

@Serializable
@XmlSerialName("Custom", WIX_NS, "")
data class WixCustom(
    @XmlSerialName("Action", "", "")
    val action: String,
    @XmlSerialName("After", "", "")
    val after: String,
    @XmlValue
    val condition: String,
)

fun toMsiVersion(version: String): String {
    val clean = version.removePrefix("v").substringBefore("-")
    val parts = clean.split(".").mapNotNull { it.trim().toIntOrNull() }
    if (parts.isEmpty()) return "1.0.0"

    if (parts.size >= 4 && parts[0] >= 2000) {
        // Map CalVer YYYY.MM.DD.HHMM -> (YYYY-2000).MM.minuteOfMonth so every component
        // satisfies Windows Installer limits (<= 255.255.65535) and stays strictly monotonic.
        val major = (parts[0] - 2000).coerceIn(0, 255)
        val minor = parts[1].coerceIn(0, 255)
        val day = parts[2]
        val hhmm = parts[3]
        val build =
            if (day in 1..31 && hhmm in 0..2359 && (hhmm % 100) < 60) {
                (day - 1) * 1440 + (hhmm / 100) * 60 + (hhmm % 100)
            } else {
                day.coerceIn(0, 65535)
            }
        return "$major.$minor.$build"
    }

    val major = parts.getOrElse(0) { 1 }.coerceIn(0, 255)
    val minor = parts.getOrElse(1) { 0 }.coerceIn(0, 255)
    val build = parts.getOrElse(2) { 0 }.coerceIn(0, 65535)
    return "$major.$minor.$build"
}

fun generateWixSource(
    metadata: AppMetadata,
    version: String,
    appDistributableDir: File,
    iconIcoFile: File?,
    licenseRtfFile: File,
): String {
    val msiVersion = toMsiVersion(version)
    val manufacturer =
        metadata.msix.publisherDisplayName
            .ifBlank { metadata.developer.name }
            .ifBlank { metadata.name }
    val upgradeCode =
        metadata.msi.upgradeCode
            .ifBlank { UUID.nameUUIDFromBytes("upgrade:${metadata.id}".toByteArray()).toString().uppercase() }
    val shortcutGuid = UUID.nameUUIDFromBytes("shortcut:${metadata.id}".toByteArray()).toString().uppercase()

    licenseRtfFile.writeText(
        "{\\rtf1\\ansi\\deff0{\\fonttbl{\\f0 Segoe UI;}}\\fs20 " +
            "${escapeRtf(metadata.name)} (${escapeRtf(version)})\\par\\par " +
            "License: ${escapeRtf(metadata.project.license)}\\par " +
            if (metadata.project.homepage.isNotBlank()) {
                "Website: ${escapeRtf(metadata.project.homepage)}\\par"
            } else {
                ""
            } +
            "}",
    )

    val hasIcon = iconIcoFile != null && iconIcoFile.isFile
    val componentIds = mutableListOf<String>()
    var counter = 0

    fun buildDirectory(
        dir: File,
        relativePrefix: String,
        id: String,
        name: String?,
    ): WixDirectory {
        val children = dir.listFiles()?.sortedWith(compareBy({ !it.isFile }, { it.name })) ?: emptyList()
        val components = mutableListOf<WixComponent>()
        val subDirs = mutableListOf<WixDirectory>()
        for (child in children) {
            val relPath = if (relativePrefix.isEmpty()) child.name else "$relativePrefix/${child.name}"
            if (child.isFile) {
                val index = counter++
                val compId = "AppComp_$index"
                val fileId = "AppFile_$index"
                val guid =
                    UUID
                        .nameUUIDFromBytes("component:${metadata.id}:$relPath".toByteArray())
                        .toString()
                        .uppercase()
                componentIds += compId
                components +=
                    WixComponent(
                        id = compId,
                        guid = guid,
                        files = listOf(WixFile(id = fileId, source = child.absolutePath)),
                    )
            } else if (child.isDirectory) {
                val dirId = "AppDir_${counter++}"
                subDirs += buildDirectory(child, relPath, id = dirId, name = child.name)
            }
        }
        return WixDirectory(
            id = id,
            name = name,
            components = components,
            directories = subDirs,
        )
    }

    val installDir =
        buildDirectory(
            dir = appDistributableDir,
            relativePrefix = "",
            id = "INSTALLFOLDER",
            name = metadata.name,
        )

    val properties =
        buildList {
            if (hasIcon) {
                add(WixProperty(id = "ARPPRODUCTICON", value = "AppIcon.ico"))
            }
            if (metadata.project.homepage.isNotBlank()) {
                val helpUrl = metadata.project.bugtracker.ifBlank { metadata.project.homepage }
                add(WixProperty(id = "ARPURLINFOABOUT", value = metadata.project.homepage))
                add(WixProperty(id = "ARPHELPLINK", value = helpUrl))
            }
            add(WixProperty(id = "WIXUI_INSTALLDIR", value = "INSTALLFOLDER"))
        }

    val uninstallCondition = """REMOVE="ALL" AND NOT UPGRADINGPRODUCTCODE"""
    val removeStartupTaskActionId = "RemoveStartupScheduledTask"

    val wixDocument =
        WixDocument(
            product =
                WixProduct(
                    name = metadata.name,
                    version = msiVersion,
                    manufacturer = manufacturer,
                    upgradeCode = upgradeCode,
                    wixPackage = WixPackage(description = metadata.summary),
                    majorUpgrade = WixMajorUpgrade(),
                    icon = if (hasIcon) WixIcon(id = "AppIcon.ico", sourceFile = iconIcoFile.absolutePath) else null,
                    properties = properties,
                    uiRef = WixUiRef(id = "WixUI_InstallDir"),
                    wixVariable = WixVariable(id = "WixUILicenseRtf", value = licenseRtfFile.absolutePath),
                    rootDirectory =
                        WixDirectory(
                            id = "TARGETDIR",
                            name = "SourceDir",
                            directories =
                                listOf(
                                    WixDirectory(
                                        id = "ProgramFiles64Folder",
                                        directories = listOf(installDir),
                                    ),
                                    WixDirectory(
                                        id = "ProgramMenuFolder",
                                        directories =
                                            listOf(
                                                WixDirectory(
                                                    id = "ApplicationProgramsFolder",
                                                    name = metadata.name,
                                                ),
                                            ),
                                    ),
                                ),
                        ),
                    directoryRef =
                        WixDirectoryRef(
                            id = "ApplicationProgramsFolder",
                            component =
                                WixComponent(
                                    id = "ApplicationShortcut",
                                    guid = shortcutGuid,
                                    shortcut =
                                        WixShortcut(
                                            id = "ApplicationStartMenuShortcut",
                                            name = metadata.name,
                                            description = metadata.summary,
                                            target = "[INSTALLFOLDER]${metadata.executable}.exe",
                                            workingDirectory = "INSTALLFOLDER",
                                            icon = if (hasIcon) "AppIcon.ico" else null,
                                        ),
                                    removeFolder =
                                        WixRemoveFolder(
                                            id = "CleanUpShortcutFolder",
                                            directory = "ApplicationProgramsFolder",
                                        ),
                                    registryValue =
                                        WixRegistryValue(
                                            root = "HKCU",
                                            key = "Software\\$manufacturer\\${metadata.name}",
                                            name = "installed",
                                            type = "integer",
                                            value = "1",
                                        ),
                                ),
                        ),
                    feature =
                        WixFeature(
                            id = "MainApplication",
                            title = metadata.name,
                            componentRefs = (componentIds + "ApplicationShortcut").map(::WixComponentRef),
                        ),
                    setProperty =
                        WixSetProperty(
                            id = removeStartupTaskActionId,
                            value = """"[System64Folder]schtasks.exe" /Delete /TN "OpenAqua" /F""",
                            before = removeStartupTaskActionId,
                            condition = uninstallCondition,
                        ),
                    customAction =
                        WixCustomAction(
                            id = removeStartupTaskActionId,
                            binaryKey = "WixCA",
                            dllEntry = "WixQuietExec64",
                        ),
                    installExecuteSequence =
                        WixInstallExecuteSequence(
                            custom =
                                WixCustom(
                                    action = removeStartupTaskActionId,
                                    after = "InstallInitialize",
                                    condition = uninstallCondition,
                                ),
                        ),
                ),
        )

    return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
        xmlSerializer.encodeToString(WixDocument.serializer(), wixDocument) + "\n"
}

private fun escapeRtf(value: String): String =
    value
        .replace("\\", "\\\\")
        .replace("{", "\\{")
        .replace("}", "\\}")
