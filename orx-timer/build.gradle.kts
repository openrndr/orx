plugins {
    id("org.openrndr.extra.convention.kotlin-multiplatform")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(openrndr.application.core)
            // repeat and timeOut return a Job
            api(sharedLibs.kotlin.coroutines)
        }
    }
}
