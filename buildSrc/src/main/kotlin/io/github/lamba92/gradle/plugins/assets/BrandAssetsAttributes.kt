package io.github.lamba92.gradle.plugins.assets

import org.gradle.api.attributes.AttributeContainer
import org.gradle.api.attributes.Category
import org.gradle.api.attributes.Usage
import org.gradle.api.model.ObjectFactory
import org.gradle.kotlin.dsl.named

object BrandAssetsAttributes {
    const val USAGE_VALUE = "openaqua-brand-assets"
    const val CATEGORY_VALUE = "brand-assets"

    fun configureAttributes(
        attributes: AttributeContainer,
        objects: ObjectFactory,
    ) {
        attributes.attribute(Usage.USAGE_ATTRIBUTE, objects.named(USAGE_VALUE))
        attributes.attribute(Category.CATEGORY_ATTRIBUTE, objects.named(CATEGORY_VALUE))
    }
}
