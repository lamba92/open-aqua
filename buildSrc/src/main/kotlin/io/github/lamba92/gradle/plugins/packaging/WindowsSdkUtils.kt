package io.github.lamba92.gradle.plugins.packaging

import java.io.File

object WindowsSdkUtils {
    fun findMakeAppxExecutable(): File? {
        val pathEnv = System.getenv("PATH") ?: ""
        for (dir in pathEnv.split(File.pathSeparator)) {
            val candidate = File(dir, "MakeAppx.exe")
            if (candidate.isFile) return candidate
        }

        val programFilesX86 = System.getenv("ProgramFiles(x86)") ?: "C:\\Program Files (x86)"
        val windowsKitsDir = File(programFilesX86, "Windows Kits\\10\\bin")
        if (windowsKitsDir.isDirectory) {
            val found =
                windowsKitsDir
                    .walk()
                    .filter { it.isFile && it.name.equals("MakeAppx.exe", ignoreCase = true) }
                    .firstOrNull { it.parentFile.name.equals("x64", ignoreCase = true) }
                    ?: windowsKitsDir
                        .walk()
                        .firstOrNull { it.isFile && it.name.equals("MakeAppx.exe", ignoreCase = true) }
            if (found != null) return found
        }

        return null
    }

    fun findWixBinariesDir(): File? {
        val pathEnv = System.getenv("PATH") ?: ""
        for (dir in pathEnv.split(File.pathSeparator)) {
            if (dir.isBlank()) continue
            val candidateDir = File(dir)
            if (File(candidateDir, "candle.exe").isFile && File(candidateDir, "light.exe").isFile) {
                return candidateDir
            }
        }

        val wixEnv = System.getenv("WIX")
        if (!wixEnv.isNullOrBlank()) {
            val wixBin = File(wixEnv, "bin")
            if (File(wixBin, "candle.exe").isFile && File(wixBin, "light.exe").isFile) {
                return wixBin
            }
        }

        val programFilesX86 = System.getenv("ProgramFiles(x86)") ?: "C:\\Program Files (x86)"
        val wixRoot = File(programFilesX86)
        if (wixRoot.isDirectory) {
            val found =
                wixRoot
                    .listFiles { file -> file.isDirectory && file.name.startsWith("WiX Toolset", ignoreCase = true) }
                    ?.sortedByDescending { it.name }
                    ?.map { File(it, "bin") }
                    ?.firstOrNull { File(it, "candle.exe").isFile && File(it, "light.exe").isFile }
            if (found != null) return found
        }

        return null
    }
}
