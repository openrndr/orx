import org.gradle.api.DefaultTask
import org.gradle.api.Project
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileCollection
import org.gradle.api.file.FileType
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.*
import org.gradle.kotlin.dsl.register
import org.gradle.process.ExecOperations
import org.gradle.work.InputChanges
import java.io.File
import java.net.URLClassLoader
import javax.inject.Inject

private class CustomClassLoader(parent: ClassLoader) : ClassLoader(parent) {
    fun findClass(file: File): Class<*> = defineClass(null, file.readBytes(), 0, file.readBytes().size)
}

abstract class CollectScreenshotsTask @Inject constructor() : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    @get:SkipWhenEmpty
    abstract val inputDir: DirectoryProperty

    @get:InputFiles
    abstract val runtimeDependencies: Property<FileCollection>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @get:Input
    @get:Optional
    abstract val ignore: ListProperty<String>

    @get:Inject
    abstract val execOperations: ExecOperations

    @get:Internal
    abstract val rootProjectDir: Property<File>

    @get:Internal
    abstract val projectDir: Property<File>

    @get:Internal
    abstract val rootDir: Property<File>

    @get:Internal
    abstract val hasKotlinMultiplatformPlugin: Property<Boolean>
    
    @get:Internal
    abstract val preloadClassDir: Property<File>

    @get:Internal
    abstract val classpathBundle: Property<FileCollection>

    @TaskAction
    fun execute(inputChanges: InputChanges) {
        val preloadClass = preloadClassDir.get()
        require(preloadClass.exists()) {
            "preload class not found: '${preloadClass.absolutePath}'"
        }

        // Execute demos and produce PNG files
        inputChanges.getFileChanges(inputDir).forEach { change ->
            if (change.fileType == FileType.DIRECTORY) return@forEach
            if (change.file.extension == "class") {
                var klassName = change.file.nameWithoutExtension
                if (klassName.dropLast(2) in ignore.get()) {
                    return@forEach
                }
                try {
                    val cp = classpathBundle.get().map {
                        it.toURI().toURL()
                    }.toTypedArray()
                    val ucl = URLClassLoader(cp)
                    val ccl = CustomClassLoader(ucl)
                    val tempClass = ccl.findClass(change.file)
                    klassName = tempClass.name
                    val klass = ucl.loadClass(klassName)
                    klass.getMethod("main")
                } catch (_: NoSuchMethodException) {
                    return@forEach
                }

                println("Collecting screenshot for $klassName")
                val imageName = klassName.replace(".", "-")
                val pngFile = "${outputDir.get().asFile}/$imageName.png"

                fun launchDemoProgram() {
                    // Unique per demo, used by the watchdog to find the demo's process
                    val screenshotPathArg = "-DscreenshotPath=$pngFile"
                    val watchdog = Thread {
                        try {
                            Thread.sleep(DEMO_TIMEOUT_SECONDS * 1000)
                        } catch (_: InterruptedException) {
                            return@Thread
                        }
                        dumpThreadsAndKill(klassName, screenshotPathArg)
                    }
                    watchdog.isDaemon = true
                    watchdog.start()
                    try {
                        execOperations.javaexec {
                            this.classpath = classpathBundle.get()
                            this.mainClass.set(klassName)
                            this.workingDir(rootProjectDir.get())
                            this.jvmArgs(
                                // A demo lives seconds, too short for C2-compiled code to pay off.
                                // C1 alone can halve CPU time.
                                "-XX:TieredStopAtLevel=1",
                                "-DtakeScreenshot=true",
                                screenshotPathArg,
                                "-Dorg.openrndr.exceptions=JVM",
                                "-Dorg.openrndr.gl3.debug=true",
                                "-Dorg.openrndr.gl3.delete_angle_on_exit=false"
                            )
                        }
                    } finally {
                        watchdog.interrupt()
                    }
                }

                // A. Create an empty image for quick tests
                //File(pngFile).createNewFile()

                // B. Create an actual image by running a demo program
                runCatching {
                    launchDemoProgram()
                }.onFailure {
                    println("Retrying $klassName after error: ${it.message}")
                    Thread.sleep(5000)
                    launchDemoProgram()
                }
            }
        }

        // List produced PNG images.
        // Only executed if there are changes in the inputDir.
        val demoImageBaseNames = outputDir.get().asFile.listFiles { file: File ->
            file.extension == "png"
        }!!.sortedBy { it.absolutePath.lowercase() }.map { it.nameWithoutExtension }

        // Update readme.md using the found PNG images
        val readme = File(projectDir.get(), "README.md")
        if (readme.exists()) {
            var readmeLines = readme.readLines().toMutableList()
            val screenshotsLine = readmeLines.indexOfFirst { it == "<!-- __demos__ -->" }
            if (screenshotsLine != -1) {
                readmeLines = readmeLines.subList(0, screenshotsLine)
            }
            readmeLines.add("<!-- __demos__ -->")
            readmeLines.add("## Demos")

            val isKotlinMultiplatform = hasKotlinMultiplatformPlugin.get()
            // demos in commonDemo run on the JVM too
            val demoSourceSetNames = if (isKotlinMultiplatform) listOf("commonDemo", "jvmDemo") else listOf("demo")

            readmeLines.addAll(demoTableOfContents(demoImageBaseNames.map { it.dropLast(2).replace("-", "/") }))

            for (demoImageBaseName in demoImageBaseNames) {
                val projectPath = projectDir.get().relativeTo(rootDir.get())

                // val url = "" // for local testing
                val url = "https://raw.githubusercontent.com/openrndr/orx/media/$projectPath/"

                val imagePath = demoImageBaseName.dropLast(2).replace("-", "/")
                val ktFilePath = demoSourceSetNames.map { "src/$it/kotlin/$imagePath.kt" }
                    .firstOrNull { File("$projectPath/$it").isFile } ?: "src/${demoSourceSetNames.last()}/kotlin/$imagePath.kt"
                val ktFile = File("$projectPath/$ktFilePath")

                val description = if (ktFile.isFile) {
                    val codeLines = ktFile.readLines()
                    val main = codeLines.indexOfFirst { it.startsWith("fun main") }
                    val head = codeLines.take(main)
                    val start = head.indexOfLast { it.startsWith("/*") }
                    val end = head.indexOfLast { it.endsWith("*/") }

                    if ((start < end) && (end < main)) {
                        codeLines.subList(start + 1, end).joinToString("\n") { line ->
                            val trimmed = line.trimStart(' ', '*')
                            if(trimmed.startsWith("@see")) "" else trimmed
                        }
                    } else {
                        println("/** comment */ missing in $projectPath/$ktFilePath")
                        ""
                    }
                } else ""

                readmeLines.add(
                    """
                    |### $imagePath
                    |
                    |$description
                    |
                    |![$demoImageBaseName](${url}images/$demoImageBaseName.webp)
                    |
                    |[source code]($ktFilePath)
                    |
                    """.trimMargin()
                )
            }
            readme.delete()
            readme.writeText(readmeLines.joinToString("\n"))
        }
    }
}

/**
 * How long a demo program may run before it is considered stuck.
 */
private const val DEMO_TIMEOUT_SECONDS = 120L

/**
 * Called when a demo program did not exit in time: prints the stack traces of all its threads, to show what
 * keeps it alive, and kills it so that the build fails instead of waiting forever.
 *
 * @param commandLineMarker a command line argument that is unique to the demo's process
 */
private fun dumpThreadsAndKill(klassName: String, commandLineMarker: String) {
    println("TIMEOUT: $klassName is still running after $DEMO_TIMEOUT_SECONDS seconds")
    val stuck = ProcessHandle.current().descendants().filter { process ->
        val info = process.info()
        info.commandLine().orElse("").contains(commandLineMarker) ||
                info.arguments().map { commandLineMarker in it }.orElse(false)
    }.toList()
    if (stuck.isEmpty()) {
        println("TIMEOUT: could not find the process of $klassName, not killing anything")
    }
    for (process in stuck) {
        runCatching {
            val jstack = File(System.getProperty("java.home"), "bin/jstack").path
            val dump = ProcessBuilder(jstack, process.pid().toString()).redirectErrorStream(true).start()
            println("Thread dump of $klassName (pid ${process.pid()}):")
            println(dump.inputStream.bufferedReader().readText())
        }.onFailure {
            println("Could not get a thread dump of $klassName: $it")
        }
        process.destroyForcibly()
    }
}

/**
 * GitHub's anchor for a markdown heading: lowercase, punctuation other than `-` and `_` removed, spaces become `-`.
 */
fun githubAnchor(heading: String): String =
    heading.lowercase().replace(Regex("[^\\p{L}\\p{N} _-]"), "").replace(' ', '-')

/**
 * Splits [items] into runs of consecutive items with the same [key], keeping their order. Unlike groupBy, items with
 * the same key that aren't next to each other end up in separate runs.
 */
private fun <T, K> runsBy(items: List<T>, key: (T) -> K): List<Pair<K, List<T>>> {
    val runs = mutableListOf<Pair<K, MutableList<T>>>()
    for (item in items) {
        val k = key(item)
        if (runs.isNotEmpty() && runs.last().first == k) runs.last().second.add(item) else runs.add(k to mutableListOf(item))
    }
    return runs
}

/**
 * A table of contents for the Demos section: a bullet per subdirectory, with a nested bullet per demo. Numbered
 * variants of a demo share a bullet: `DemoAdjustContour01`, `DemoAdjustContour02` becomes `DemoAdjustContour 01, 02`.
 * Demos are listed in the order of [imagePaths], which is the order their images appear in, so only consecutive
 * demos are grouped. Empty when all demos are in the top-level directory, since the list of headings is then flat
 * already.
 *
 * @param imagePaths demo paths relative to the demo source root, without extension, e.g. `arcer/DemoArcer01`
 */
fun demoTableOfContents(imagePaths: List<String>): List<String> {
    if (imagePaths.none { '/' in it }) return emptyList()
    val numbered = Regex("(.*?)(\\d+)$")
    val toc = runsBy(imagePaths) { it.substringBeforeLast('/', "") }.flatMap { (directory, paths) ->
        val indent = if (directory.isEmpty()) "" else "  "
        // group on the name without its trailing number; names without one are kept apart from numbered ones
        val variants = runsBy(paths) { path ->
            val name = path.substringAfterLast('/')
            numbered.matchEntire(name)?.let { it.groupValues[1] + "#" } ?: name
        }
        val bullets = variants.map { (_, group) ->
            val name = group.first().substringAfterLast('/')
            val match = numbered.matchEntire(name)
            if (group.size == 1 || match == null) {
                "$indent- [$name](#${githubAnchor(group.first())})"
            } else {
                val numbers = group.joinToString(", ") { path ->
                    "[${numbered.matchEntire(path.substringAfterLast('/'))!!.groupValues[2]}](#${githubAnchor(path)})"
                }
                "$indent- ${match.groupValues[1]} $numbers"
            }
        }
        if (directory.isEmpty()) bullets else listOf("- **$directory**") + bullets
    }
    return toc + ""
}

object ScreenshotsHelper {
    fun collectScreenshots(
        project: Project,
        sourceSet: SourceSet,
        config: CollectScreenshotsTask.() -> Unit
    ): CollectScreenshotsTask {
        val task = project.tasks.register<CollectScreenshotsTask>("collectScreenshots").get()
        task.outputDir.set(project.file(project.projectDir.toString() + "/images"))
        val inputDirFile = File(project.layout.buildDirectory.get().asFile, "classes/kotlin/${sourceSet.name}")
        val preloadClassDirFile = File(project.rootProject.projectDir, "build-logic/orx-convention/build/classes/kotlin/preload")
        task.inputDir.set(inputDirFile)
        task.runtimeDependencies.set(sourceSet.runtimeClasspath)
        task.rootProjectDir.set(project.rootProject.projectDir)
        task.projectDir.set(project.projectDir)
        task.rootDir.set(project.rootDir)
        task.hasKotlinMultiplatformPlugin.set(project.plugins.hasPlugin("org.jetbrains.kotlin.multiplatform"))
        task.preloadClassDir.set(preloadClassDirFile)
        task.classpathBundle.set(project.files(inputDirFile, preloadClassDirFile, sourceSet.runtimeClasspath))
        task.config()
        task.dependsOn(sourceSet.output)
        return task
    }
}
