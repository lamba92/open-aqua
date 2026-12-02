import io.github.lamba92.gradle.plugins.assets.BrandAssetsAttributes
import org.gradle.api.file.Directory
import org.gradle.api.file.RegularFile
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Sync

abstract class BrandAssetsConsumerExtension(
    val directory: Provider<Directory>,
) {
    fun file(relativePath: String): Provider<RegularFile> = directory.map { it.file(relativePath) }
}

val brandAssets = configurations.dependencyScope("brandAssets")

val resolvedBrandAssets =
    configurations.resolvable("resolvedBrandAssets") {
        extendsFrom(brandAssets.get())
        attributes {
            BrandAssetsAttributes.configureAttributes(this, objects)
        }
    }

val syncBrandAssets =
    tasks.register<Sync>("syncBrandAssets") {
        group = "branding"
        description = "Syncs resolved brand assets into the local build directory"
        from(resolvedBrandAssets)
        into(layout.buildDirectory.dir("generated/brandAssets"))
    }

val syncedBrandAssetsDir: Provider<Directory> = layout.dir(syncBrandAssets.map { it.destinationDir })

extensions.create<BrandAssetsConsumerExtension>("brandAssetsConsumer", syncedBrandAssetsDir)
