plugins {
    id("org.openrndr.extra.convention.kotlin-multiplatform")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(openrndr.application.core)
            implementation(openrndr.math)
            api(project(":orx-mesh"))
        }

        getByName("jvmTest") {
            dependencies {
                // a program with a GL context, saveOBJ reads vertex buffers back from the GPU
                implementation(project(":testing"))
            }
        }

        jvmDemo.dependencies {
            implementation(project(":orx-camera"))
            implementation(project(":orx-mesh-generators"))
        }
    }
}

tasks.named<Test>("jvmTest") {
    // every test class that uses the test fixture opens a window, opening more than one window per JVM is unreliable
    forkEvery = 1
    if (org.gradle.nativeplatform.platform.internal.DefaultNativePlatform.getCurrentOperatingSystem().isMacOsX) {
        jvmArgs("-XstartOnFirstThread")
    }
}
