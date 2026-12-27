plugins {
    id("org.openrndr.extra.convention.kotlin-multiplatform")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(openrndr.application.core)
            api(openrndr.math)
            api(openrndr.color)
            api(project(":orx-mesh"))
            api(openrndr.shape)
            api(project(":orx-triangulation"))
            // the companion of Linearity of openrndr-color is a serializer factory, which the compilers of js and wasm resolve
            implementation(sharedLibs.kotlin.serialization.core)
        }

        commonTest.dependencies {
            implementation(project(":orx-mesh-generators"))
        }

        jvmDemo.dependencies {
            implementation(project(":orx-mesh-generators"))
            implementation(project(":orx-camera"))
        }
    }
}
