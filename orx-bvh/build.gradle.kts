plugins {
    id("org.openrndr.extra.convention.kotlin-multiplatform")
}

kotlin {
    jvm {
        testRuns["test"].executionTask {
            useJUnitPlatform {
            }
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":orx-mesh"))
            implementation(project(":orx-parameters"))
            implementation(project(":orx-shader-phrases"))
            implementation(openrndr.application.core)
            implementation(openrndr.draw)
            implementation(openrndr.filter)
            implementation(sharedLibs.kotlin.reflect)
            implementation(sharedLibs.kotlin.coroutines)
        }

        jvmDemo.dependencies {
            implementation(project(":orx-noise"))
            implementation(project(":orx-camera"))
            implementation(project(":orx-mesh-generators"))
            implementation(project(":orx-obj-loader"))
        }
    }
}
