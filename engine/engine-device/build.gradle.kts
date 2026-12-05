plugins {
    openaqua.convention.multiplatform
}

kotlin {
    linuxX64()
    linuxArm64()
    mingwX64 {
        compilations.getByName("main") {
            cinterops {
                create("winhid") {
                    defFile(file("src/mingwMain/cinterop/winhid.def"))
                }
            }
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(projects.engine)
            api(projects.coreModel.coreModelDevice)
            api(libs.kodein.di)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
