package org.openrndr.extra.convention

import CollectScreenshotsTask
import GenerateWebDemosTask
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.nativeplatform.platform.internal.DefaultNativePlatform
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion
import org.jetbrains.kotlin.gradle.plugin.KotlinSourceSetTree
import org.jetbrains.kotlin.gradle.targets.js.ir.KotlinJsIrSubTarget
import org.jetbrains.kotlin.gradle.targets.js.ir.KotlinJsIrTarget
import org.jetbrains.kotlin.gradle.targets.js.ir.WebpackConfigurator
import org.jetbrains.kotlin.gradle.targets.js.webpack.KotlinWebpack
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask
import org.jetbrains.kotlin.gradle.tasks.Kotlin2JsCompile
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile

val libs = extensions.getByType(VersionCatalogsExtension::class.java).named("libs")
val sharedLibs = extensions.getByType(VersionCatalogsExtension::class.java).named("sharedLibs")
val openrndr = extensions.getByType(VersionCatalogsExtension::class.java).named("openrndr")

val shouldPublish = project.name.startsWith("orx-")

/**
 * Demos in src/commonDemo run on the JVM and in the browser, demos in src/webDemo only in the browser. A module that
 * has either gets demo compilations for JS and Wasm, see GenerateWebDemosTask.
 */
val webDemoSourceDirs = listOf("commonDemo", "webDemo").map { layout.projectDirectory.dir("src/$it/kotlin") }
val hasWebDemos = webDemoSourceDirs.any { it.asFile.isDirectory }
val webDemoFiles = rootProject.layout.projectDirectory.dir("build-logic/orx-convention/web-demo")

/**
 * Adds a demo compilation that is built into a web page with a dev server, like the main compilation of an application.
 */
fun KotlinJsIrTarget.addWebDemoCompilation() {
    val main = compilations.getByName("main")
    val demo = compilations.create("demo") {
        associateWith(main)
    }
    binaries.executable(demo)
    browser {
        // the Kotlin plugin only sets up webpack and the dev server for the main compilation
        WebpackConfigurator(this as KotlinJsIrSubTarget).run {
            setupRun(demo)
            setupBuild(demo)
        }
    }
}

plugins {
    kotlin("multiplatform")
    `maven-publish`
    id("org.openrndr.extra.convention.component-metadata-rule")
    id("org.openrndr.extra.convention.dokka")
    signing
}
if (shouldPublish) {
    apply(plugin = "com.gradleup.nmcp")
}

repositories {
    mavenCentral()
    mavenLocal()
}

group = "org.openrndr.extra"

tasks.withType<KotlinCompilationTask<*>> {
    compilerOptions {
        apiVersion.set(
            KotlinVersion.valueOf("KOTLIN_${libs.findVersion("kotlinApi").get().displayName.replace(".", "_")}")
        )
        languageVersion.set(
            KotlinVersion.valueOf("KOTLIN_${libs.findVersion("kotlinLanguage").get().displayName.replace(".", "_")}")
        )
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }
}

tasks.withType<KotlinJvmCompile>().configureEach {
    compilerOptions {
        jvmTarget.set(JvmTarget.fromTarget(libs.findVersion("jvmTarget").get().displayName))
        freeCompilerArgs.add("-Xjdk-release=${libs.findVersion("jvmTarget").get().displayName}")
    }
}

// compact object headers (JEP 519) reduce the heap size of small objects like vectors and colors
tasks.withType<Test>().configureEach {
    jvmArgs("-XX:+UseCompactObjectHeaders")
}

kotlin {
    if (hasWebDemos) {
        // commonDemo, webDemo, jsDemo and wasmJsDemo for the demo compilations, like commonTest for the test ones
        @OptIn(ExperimentalKotlinGradlePluginApi::class)
        applyDefaultHierarchyTemplate {
            withSourceSetTree(KotlinSourceSetTree("demo"))
        }
    } else {
        applyDefaultHierarchyTemplate()
    }
    jvm {
        compilations {
            val main = getByName("main")

            create("demo") {
                associateWith(main)
                tasks.register<CollectScreenshotsTask>("collectScreenshots") {
                    description = "Run all ORX demos to generate screenshots"
                    // since Kotlin 2.1.20 output.classesDirs no longer contains a single file
                    inputDir.set(output.classesDirs.filter { it.path.contains("classes/kotlin") }.singleFile)
                    runtimeDependencies.set(runtimeDependencyFiles)
                    outputDir.set(project.file(project.projectDir.toString() + "/images"))
                    rootProjectDir.set(project.rootProject.projectDir)
                    projectDir.set(project.projectDir)
                    rootDir.set(project.rootDir)
                    hasKotlinMultiplatformPlugin.set(project.plugins.hasPlugin("org.jetbrains.kotlin.multiplatform"))
                    preloadClassDir.set(File(project.rootProject.projectDir, "build-logic/orx-convention/build/classes/kotlin/preload"))
                    classpathBundle.set(project.files(inputDir, preloadClassDir, runtimeDependencyFiles))
                    dependsOn(compileTaskProvider)
                }

//                dependencies {
//                        runtimeOnly(openrndr.findLibrary("application-glfw").get())
//
//                }
            }
        }
        testRuns["test"].executionTask {
            useJUnitPlatform()
            testLogging.exceptionFormat = TestExceptionFormat.FULL
        }

        @OptIn(ExperimentalKotlinGradlePluginApi::class)
        mainRun {
            classpath(kotlin.jvm().compilations.getByName("demo").output.allOutputs)
            classpath(kotlin.jvm().compilations.getByName("demo").configurations.runtimeDependencyConfiguration!!)
        }
    }

    js {
        browser()
        nodejs()
        if (hasWebDemos) (this as KotlinJsIrTarget).addWebDemoCompilation()
    }

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser()
        nodejs()
        if (hasWebDemos) (this as KotlinJsIrTarget).addWebDemoCompilation()
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.findLibrary("kotlin-stdlib").get())
            implementation(sharedLibs.findLibrary("kotlin-logging").get())
        }

        commonTest.dependencies {
            implementation(libs.findLibrary("kotlin-test").get())
        }

        jvmTest.dependencies {
            runtimeOnly(sharedLibs.findBundle("jupiter").get())
            runtimeOnly(sharedLibs.findLibrary("slf4j.simple").get())
        }

        getByName("jvmDemo").dependencies {
            implementation(openrndr.findLibrary("application-core").get())
            implementation(openrndr.findLibrary("orextensions").get())

            if (findProperty("openrndr.application.backend") == null) {
                runtimeOnly(openrndr.findLibrary("application-sdl").get())
            } else {
                runtimeOnly(openrndr.findLibrary(findProperty("openrndr.application.backend") as String).get())
            }

            runtimeOnly(openrndr.findLibrary("application-sdl").get())
            runtimeOnly(sharedLibs.findLibrary("slf4j-simple").get())
        }

        if (hasWebDemos) {
            getByName("commonDemo").dependencies {
                implementation(openrndr.findLibrary("application-core").get())
            }
            getByName("webDemo").dependencies {
                // openrndr's module catalog has no entry for the WebGL backend
                val version = openrndr.findLibrary("application-core").get().get().version
                implementation("org.openrndr:openrndr-webgl:$version")
            }
        }
    }
}

if (hasWebDemos) {
    val generateWebDemos = tasks.register<GenerateWebDemosTask>("generateWebDemos") {
        sourceDirs.from(webDemoSourceDirs)
        pageTemplate.set(webDemoFiles.file("index.html"))
        title.set(project.name)
        kotlinOutputDir.set(layout.buildDirectory.dir("generated/webDemo/kotlin"))
        resourcesOutputDir.set(layout.buildDirectory.dir("generated/webDemo/resources"))
    }
    kotlin.sourceSets.getByName("webDemo").resources.srcDir(generateWebDemos.flatMap { it.resourcesOutputDir })
    // files served next to the page, like favicon.ico
    kotlin.sourceSets.getByName("webDemo").resources.srcDir(webDemoFiles.dir("static"))

    // the browser compiles the generated copies of the demos instead of the demos themselves
    val webDemoPaths = webDemoSourceDirs.map { it.asFile.toPath() }
    tasks.withType<Kotlin2JsCompile>().matching { it.name in setOf("compileDemoKotlinJs", "compileDemoKotlinWasmJs") }
        .configureEach {
            exclude { element -> webDemoPaths.any { element.file.toPath().startsWith(it) } }
            source(generateWebDemos.flatMap { it.kotlinOutputDir })
            // The Kotlin plugin still tracks the original demos in other task inputs, so after an edit to one the
            // incremental compiler throws a NullPointerException in IncrementalJsCache. Kotlin 2.4.21 then prints
            // "Incremental compilation failed: null" and compiles everything again; Kotlin 2.5.0 fails the build.
            // Turning incremental compilation off takes incrementalJsKlib too, which only the
            // kotlin.incremental.js.klib property sets, for every JS compilation of the module. runCatching hides a
            // missing field: if a Kotlin update removes it, that error comes back after editing a demo.
            incremental = false
            runCatching {
                Kotlin2JsCompile::class.java.getDeclaredField("incrementalJsKlib").apply { isAccessible = true }
                    .setBoolean(this, false)
            }
        }

    // CI compiles the JVM demos when it collects screenshots, nothing runs the browser demos, so check compiles them
    tasks.named("check") {
        dependsOn("compileDemoKotlinJs", "compileDemoKotlinWasmJs")
    }

    // a local value: the configuration cache can't store a reference to this script
    val webpackConfigDirectory = webDemoFiles.dir("webpack.config.d").asFile
    tasks.withType<KotlinWebpack>().configureEach {
        if (compilation.name == "demo") {
            // the name the page template loads
            mainOutputFileName.set("openrndr-program.js")
            webpackConfigApplier {
                configDirectory = webpackConfigDirectory
            }
        }
    }
}

val isReleaseVersion = !(version.toString()).endsWith("SNAPSHOT")

if (shouldPublish) {
    publishing {
        publications {
            val fjdj = tasks.register("fakeJavaDocJar", Jar::class) {
                archiveClassifier.set("javadoc")
            }
            named("js") {
                this as MavenPublication
                versionMapping {
                    allVariants {
                        fromResolutionOf("jsMainResolvableDependenciesMetadata")
                    }
                }
            }
            named("jvm") {
                this as MavenPublication
                this.artifact(fjdj)
                versionMapping {
                    allVariants {
                        fromResolutionOf("jvmMainResolvableDependenciesMetadata")
                    }
                }
            }
            named("kotlinMultiplatform") {
                this as MavenPublication
                versionMapping {
                    allVariants {
                        fromResolutionOf("commonMainResolvableDependenciesMetadata")
                    }
                }
            }
            all {
                this as MavenPublication
                pom {
                    name.set(project.name)
                    description.set(project.name)
                    url.set("https://openrndr.org")
                    developers {
                        developer {
                            id.set("edwinjakobs")
                            name.set("Edwin Jakobs")
                            email.set("edwin@openrndr.org")
                        }
                    }

                    licenses {
                        license {
                            name.set("BSD-2-Clause")
                            url.set("https://github.com/openrndr/orx/blob/master/LICENSE")
                            distribution.set("repo")
                        }
                    }

                    scm {
                        connection.set("scm:git:git@github.com:openrndr/orx.git")
                        developerConnection.set("scm:git:ssh://github.com/openrndr/orx.git")
                        url.set("https://github.com/openrndr/orx")
                    }
                }
            }
        }
    }

    signing {
        setRequired({ isReleaseVersion && gradle.taskGraph.hasTask("publish") })
        sign(publishing.publications)
    }
}

tasks.withType<JavaExec>().matching { it.name == "jvmRun" }.configureEach {
    workingDir = rootDir
    val os: OperatingSystem? = DefaultNativePlatform.getCurrentOperatingSystem()
    if (os?.name == "Mac OS X") {
        setJvmArgs(listOf("-XstartOnFirstThread"))
    }
    // compact object headers (JEP 519) reduce the heap size of small objects like vectors and colors.
    // ZGC keeps garbage collection pauses well below a frame, which avoids dropped frames in programs that allocate a lot
    jvmArgs("-XX:+UseCompactObjectHeaders", "-XX:+UseZGC")
}
