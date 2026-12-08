plugins {
    openaqua.convention.jvm
    application
    openaqua.assets.producer
}

application {
    mainClass = "io.github.lamba92.openaqua.brand.BrandAssetGeneratorKt"
}

dependencies {
    implementation(projects.coreTheme)
}

val generateBrandAssets =
    tasks.register<JavaExec>("generateBrandAssets") {
        group = "branding"
        description = "Generates all OpenAqua SVG, PNG, ICO, and ICNS brand assets into assets/generated/ and syncs runtime icons."
        classpath = sourceSets.main.get().runtimeClasspath
        mainClass = application.mainClass
        args(
            project.file("generated").absolutePath,
            rootProject.file("app-compose/src/commonMain/composeResources").absolutePath,
        )
        jvmArgs("-Djava.awt.headless=true")
    }
