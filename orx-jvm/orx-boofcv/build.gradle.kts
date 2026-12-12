plugins {
    id("org.openrndr.extra.convention.kotlin-jvm")
}

tasks.test {
    // test classes that use the application test fixture open a window, opening more than one window per JVM is
    // unreliable
    forkEvery = 1
}

dependencies {
    implementation(openrndr.application.core)
    implementation(openrndr.math)
    demoImplementation(project(":orx-shapes"))
    demoImplementation(openrndr.bundles.video)
    // a program with a GL context for the tests of the color buffer conversions
    testImplementation(project(":testing"))
    api(libs.boofcv)
}