package io.github.lamba92.gradle.plugins.packaging

import java.io.File
import java.util.UUID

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
    val installDirContent = StringBuilder()
    var counter = 0

    fun appendDirectoryEntries(
        dir: File,
        relativePrefix: String,
        indent: String,
    ) {
        val children = dir.listFiles()?.sortedWith(compareBy({ !it.isFile }, { it.name })) ?: return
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
                installDirContent.appendLine("""$indent<Component Id="$compId" Guid="$guid" Win64="yes">""")
                installDirContent.appendLine(
                    """$indent    <File Id="$fileId" Source="${escapeXml(child.absolutePath)}" KeyPath="yes" />""",
                )
                installDirContent.appendLine("""$indent</Component>""")
            } else if (child.isDirectory) {
                val dirId = "AppDir_${counter++}"
                installDirContent.appendLine("""$indent<Directory Id="$dirId" Name="${escapeXml(child.name)}">""")
                appendDirectoryEntries(child, relPath, "$indent    ")
                installDirContent.appendLine("""$indent</Directory>""")
            }
        }
    }

    appendDirectoryEntries(appDistributableDir, "", "                        ")

    val iconBlock =
        if (hasIcon) {
            """
            <Icon Id="AppIcon.ico" SourceFile="${escapeXml(iconIcoFile.absolutePath)}" />
            <Property Id="ARPPRODUCTICON" Value="AppIcon.ico" />
            """.trimIndent()
        } else {
            ""
        }

    val homepageProps =
        if (metadata.project.homepage.isNotBlank()) {
            val helpUrl = escapeXml(metadata.project.bugtracker.ifBlank { metadata.project.homepage })
            """
            <Property Id="ARPURLINFOABOUT" Value="${escapeXml(metadata.project.homepage)}" />
            <Property Id="ARPHELPLINK" Value="$helpUrl" />
            """.trimIndent()
        } else {
            ""
        }

    val shortcutIconAttr = if (hasIcon) """ Icon="AppIcon.ico"""" else ""
    val componentRefs = componentIds.joinToString("\n") { """                <ComponentRef Id="$it" />""" }

    return """<?xml version="1.0" encoding="UTF-8"?>
<Wix xmlns="http://schemas.microsoft.com/wix/2006/wi">
    <Product
        Id="*"
        Name="${escapeXml(metadata.name)}"
        Language="1033"
        Version="$msiVersion"
        Manufacturer="${escapeXml(manufacturer)}"
        UpgradeCode="$upgradeCode">

        <Package
            InstallerVersion="500"
            Compressed="yes"
            InstallScope="perMachine"
            Platform="x64"
            Description="${escapeXml(metadata.summary)}" />

        <MajorUpgrade DowngradeErrorMessage="A newer version of [ProductName] is already installed." />
        <MediaTemplate EmbedCab="yes" />

        ${iconBlock.prependIndent("        ").trimStart()}
        ${homepageProps.prependIndent("        ").trimStart()}

        <Property Id="WIXUI_INSTALLDIR" Value="INSTALLFOLDER" />
        <UIRef Id="WixUI_InstallDir" />
        <WixVariable Id="WixUILicenseRtf" Value="${escapeXml(licenseRtfFile.absolutePath)}" />

        <Directory Id="TARGETDIR" Name="SourceDir">
            <Directory Id="ProgramFiles64Folder">
                <Directory Id="INSTALLFOLDER" Name="${escapeXml(metadata.name)}">
${installDirContent.toString().trimEnd()}
                </Directory>
            </Directory>
            <Directory Id="ProgramMenuFolder">
                <Directory Id="ApplicationProgramsFolder" Name="${escapeXml(metadata.name)}" />
            </Directory>
        </Directory>

        <DirectoryRef Id="ApplicationProgramsFolder">
            <Component Id="ApplicationShortcut" Guid="$shortcutGuid" Win64="yes">
                <Shortcut
                    Id="ApplicationStartMenuShortcut"
                    Name="${escapeXml(metadata.name)}"
                    Description="${escapeXml(metadata.summary)}"
                    Target="[INSTALLFOLDER]${escapeXml(metadata.executable)}.exe"
                    WorkingDirectory="INSTALLFOLDER"$shortcutIconAttr />
                <RemoveFolder Id="CleanUpShortcutFolder" Directory="ApplicationProgramsFolder" On="uninstall" />
                <RegistryValue
                    Root="HKCU"
                    Key="Software\${escapeXml(manufacturer)}\${escapeXml(metadata.name)}"
                    Name="installed"
                    Type="integer"
                    Value="1"
                    KeyPath="yes" />
            </Component>
        </DirectoryRef>

        <Feature Id="MainApplication" Title="${escapeXml(metadata.name)}" Level="1">
$componentRefs
            <ComponentRef Id="ApplicationShortcut" />
        </Feature>
    </Product>
</Wix>
"""
}

private fun escapeXml(value: String): String =
    buildString(value.length) {
        for (ch in value) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }

private fun escapeRtf(value: String): String =
    value
        .replace("\\", "\\\\")
        .replace("{", "\\{")
        .replace("}", "\\}")
