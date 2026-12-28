package org.openrndr.extra.convention

import CollectScreenshotsTask
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.nativeplatform.platform.internal.DefaultNativePlatform
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile

val libs = extensions.getByType(VersionCatalogsExtension::class.java).named("libs")
val sharedLibs = extensions.getByType(VersionCatalogsExtension::class.java).named("sharedLibs")
val openrndr = extensions.getByType(VersionCatalogsExtension::class.java).named("openrndr")

val shouldPublish = project.name.startsWith("orx-")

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

// the per-test timeout of the js tests in node, and of the js and wasmJs tests in the browser in karma.config.d
val testTimeout = "30s"
val karmaConfig = rootDir.resolve("karma.config.d")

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
    applyDefaultHierarchyTemplate()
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
        browser { testTask { useKarma { useChromeHeadless(); useConfigDirectory(karmaConfig) } } }
        nodejs { testTask { useMocha { timeout = testTimeout } } }
    }

    wasmJs() {
        browser { testTask { useKarma { useChromeHeadless(); useConfigDirectory(karmaConfig) } } }
        // in node, wasmJs tests run without mocha and without a timeout per test
        nodejs()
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
    }
}

val isReleaseVersion = !(version.toString()).endsWith("SNAPSHOT")

if (shouldPublish) {
    publishing {
        publications {
            val fjdj = tasks.register("fakeJavaDocJar", Jar::class) {
                archiveClassifier.set("javadoc")
            }
            // published on its own only without the Kotlin archive format, which puts it in kotlinMultiplatform
            matching { it.name == "js" }.configureEach {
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
