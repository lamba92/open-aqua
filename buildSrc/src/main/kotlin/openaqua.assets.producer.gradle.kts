import io.github.lamba92.gradle.plugins.assets.BrandAssetsAttributes
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.model.ObjectFactory
import javax.inject.Inject

abstract class BrandAssetsProducerExtension
    @Inject
    constructor(
        objects: ObjectFactory,
    ) {
        val assetsDirectory: DirectoryProperty = objects.directoryProperty()
    }

val brandAssetsProducer = extensions.create<BrandAssetsProducerExtension>("brandAssetsProducer")
brandAssetsProducer.assetsDirectory.convention(layout.projectDirectory.dir("generated"))

configurations.consumable("brandAssetsElements") {
    attributes {
        BrandAssetsAttributes.configureAttributes(this, objects)
    }
    outgoing.artifact(brandAssetsProducer.assetsDirectory)
}
