import java.lang.reflect.Modifier
import java.net.URLClassLoader
import java.util.jar.JarFile

plugins {
    id("java-library")
    id("com.gradleup.shadow") version "9.6.1"
    id("xyz.jpenilla.run-paper") version "3.1.0"
}

val testServerVersions = providers.gradleProperty("testServerVersions").get().split(",").map { it.trim() }

val paperApi = providers.gradleProperty("paperApi").getOrElse(testServerVersions.last())
val paperApiVersion = if (paperApi.startsWith("1.")) "$paperApi-R0.1-SNAPSHOT" else "$paperApi.build.+"

val mockBukkit = "org.mockbukkit.mockbukkit:mockbukkit-v26.3:4.130.0"
val mockBukkitPaperApi = providers.provider<String> {
    val dependency = dependencies.create(mockBukkit) as ExternalModuleDependency
    dependency.isTransitive = false
    val jar = configurations.detachedConfiguration(dependency).singleFile
    JarFile(jar).use { "io.papermc.paper:paper-api:" + it.manifest.mainAttributes.getValue("Paper-Version") }
}

fun serverJava(mc: String): Int {
    val parts = mc.split(".").map { it.toIntOrNull() ?: 0 }
    val major = parts.getOrElse(0) { 0 }
    val minor = parts.getOrElse(1) { 0 }
    val patch = parts.getOrElse(2) { 0 }
    return when {
        major > 1 -> 25
        minor > 20 || (minor == 20 && patch >= 5) -> 21
        minor <= 17 -> 16
        else -> 17
    }
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:$paperApiVersion")
    implementation("com.fasterxml.jackson.core:jackson-databind:2.23.0")
    implementation("org.bstats:bstats-bukkit:3.2.1")

    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation(mockBukkit)
    testImplementation(mockBukkitPaperApi)
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

configurations.all {
    if (isCanBeResolved) {
        attributes {
            attribute(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 25)
        }
    }
}

tasks {
    withType<JavaCompile> {
        options.encoding = "UTF-8"
        options.release.set(16)
    }

    compileTestJava {
        options.release.set(25)
    }

    test {
        useJUnitPlatform()
        systemProperty("bstats.relocatecheck", "false")
    }

    shadowJar {
        relocate("com.fasterxml.jackson", "com.desoi.structra.jackson")
        relocate("org.bstats", "com.desoi.structra.bstats")
        archiveClassifier.set("")
        isZip64 = true
    }

    processResources {
        val props = mapOf("version" to project.version.toString())
        inputs.properties(props)
        filesMatching("plugin.yml") {
            expand(props)
        }
    }

    build {
        dependsOn(shadowJar)
    }

    withType<xyz.jpenilla.runpaper.task.RunServer>().configureEach {
        val mcVersion = providers.gradleProperty("mcVersion").getOrElse(testServerVersions.last())
        minecraftVersion(mcVersion)
        runDirectory.set(file(providers.gradleProperty("bootTestDir").getOrElse("run")))
        javaLauncher.set(project.extensions.getByType<JavaToolchainService>().launcherFor {
            languageVersion.set(JavaLanguageVersion.of(serverJava(mcVersion)))
        })
        jvmArgs("-Xms2G", "-Xmx2G", "-Dcom.mojang.eula.agree=true")
        pluginJars(fileTree("dev-plugins") { include("*.jar") })
    }

    register<xyz.jpenilla.runpaper.task.RunServer>("runServerHotswap") {
        group = "run paper"
        description = "Runs the test server on JetBrains Runtime for hot reload while debugging."
        pluginJars(shadowJar.flatMap { it.archiveFile })
        javaLauncher.set(project.extensions.getByType<JavaToolchainService>().launcherFor {
            vendor.set(JvmVendorSpec.JETBRAINS)
            languageVersion.set(JavaLanguageVersion.of(25))
        })
        jvmArgs("-XX:+AllowEnhancedClassRedefinition")
    }
}

tasks.register("generateBlockStatesReport") {
    group = "documentation"
    description = "Exports org.bukkit.block.BlockState implementations and their methods to a txt file."

    // Not compatible with the configuration cache because it uses reflection/classloading.
    notCompatibleWithConfigurationCache("This task loads JARs using reflection, which is not supported by the configuration cache.")

    // Can be overridden with -PblockStatesOutputDir=/your/directory
    val outputDir = file((findProperty("blockStatesOutputDir") as String?)
        ?: "${project.projectDir}/reports/blockstates")

    // Resolve eagerly during configuration and pass the resulting File Set to doLast.
    val classpathFiles = configurations.compileClasspath.get().files

    inputs.files(classpathFiles)
    outputs.dir(outputDir)

    doLast {
        println("Task JVM: ${System.getProperty("java.version")}")
        println("Task JVM home: ${System.getProperty("java.home")}")

        val paperJar = classpathFiles.firstOrNull { it.name.contains("paper-api") }
            ?: throw GradleException("paper-api JAR could not be found on the compileClasspath!")

        // Extract the version from the JAR file name (e.g. paper-api-1.20.1-R0.1-SNAPSHOT.jar)
        val paperVersion = Regex("""paper-api-(.+)\.jar""").find(paperJar.name)
            ?.groupValues?.get(1) ?: "unknown"

        val urls = classpathFiles.map { it.toURI().toURL() }.toTypedArray()
        URLClassLoader(urls, javaClass.classLoader).use { loader ->
            val blockStateClass = loader.loadClass("org.bukkit.block.BlockState")

            data class Entry(val name: String, val interfaces: List<String>, val methods: List<String>)
            val results = mutableListOf<Entry>()

            JarFile(paperJar).use { jar ->
                jar.entries().asSequence()
                    .filter { it.name.endsWith(".class") && !it.name.startsWith("META-INF") }
                    .forEach { entry ->
                        val className = entry.name.removeSuffix(".class").replace('/', '.')
                        try {
                            val clazz = loader.loadClass(className)
                            if (clazz == blockStateClass) return@forEach
                            if (!blockStateClass.isAssignableFrom(clazz)) return@forEach

                            val interfaces = clazz.interfaces.map { it.simpleName }.sorted()

                            val methods = clazz.declaredMethods
                                .filter { Modifier.isPublic(it.modifiers) && !it.isSynthetic && !it.isBridge }
                                .sortedWith(compareBy({ it.name }, { it.parameterTypes.joinToString(",") { p -> p.name } }))
                                .map { m ->
                                    val params = m.parameterTypes.joinToString(", ") { p -> p.simpleName }
                                    val deprecated = if (m.isAnnotationPresent(Deprecated::class.java)) " [DEPRECATED]" else ""
                                    "${m.returnType.simpleName} ${m.name}($params)$deprecated"
                                }

                            results += Entry(clazz.simpleName, interfaces, methods)
                        } catch (_: Throwable) {
                            // Silently skip classes whose dependencies could not be loaded.
                        }
                    }
            }

            results.sortBy { it.name }

            outputDir.mkdirs()
            val outFile = File(outputDir, "block_states.txt")
            outFile.bufferedWriter().use { w ->
                w.write("# paper-api version: $paperVersion\n\n")
                for (e in results) {
                    w.write(e.name)
                    if (e.interfaces.isNotEmpty()) {
                        w.write(" implements ${e.interfaces.joinToString(", ")}")
                    }
                    w.write(":\n")
                    if (e.methods.isEmpty()) {
                        w.write("  (no declared methods)\n")
                    } else {
                        e.methods.forEach { w.write("  * $it\n") }
                    }
                    w.write("\n")
                }
            }
            logger.lifecycle("Block states report written to: ${outFile.absolutePath}")
        }
    }
}

tasks.register("generateEntitiesReport") {
    group = "documentation"
    description = "Exports org.bukkit.entity.Entity and its sub types with their parents and methods to a txt file."

    notCompatibleWithConfigurationCache("This task loads JARs using reflection, which is not supported by the configuration cache.")

    val outputDir = file((findProperty("entitiesOutputDir") as String?)
        ?: "${project.projectDir}/reports/entities")

    val classpathFiles = configurations.compileClasspath.get().files

    inputs.files(classpathFiles)
    outputs.dir(outputDir)

    doLast {
        val paperJar = classpathFiles.firstOrNull { it.name.contains("paper-api") }
            ?: throw GradleException("paper-api JAR could not be found on the compileClasspath!")

        val paperVersion = Regex("""paper-api-(.+)\.jar""").find(paperJar.name)
            ?.groupValues?.get(1) ?: "unknown"

        val urls = classpathFiles.map { it.toURI().toURL() }.toTypedArray()
        URLClassLoader(urls, javaClass.classLoader).use { loader ->
            val entityClass = loader.loadClass("org.bukkit.entity.Entity")

            fun ancestors(clazz: Class<*>): List<String> {
                val seen = linkedSetOf<String>()
                val queue = ArrayDeque(clazz.interfaces.toList() + listOfNotNull(clazz.superclass))
                while (queue.isNotEmpty()) {
                    val next = queue.removeFirst()
                    if (next == Any::class.java || !seen.add(next.simpleName)) continue
                    queue.addAll(next.interfaces)
                    next.superclass?.let { queue.add(it) }
                }
                return seen.toList()
            }

            data class Entry(val name: String, val qualifiedName: String, val parents: List<String>, val ancestors: List<String>, val methods: List<String>)
            val results = mutableListOf<Entry>()

            JarFile(paperJar).use { jar ->
                jar.entries().asSequence()
                    .filter { it.name.endsWith(".class") && !it.name.startsWith("META-INF") }
                    .forEach { entry ->
                        val className = entry.name.removeSuffix(".class").replace('/', '.')
                        try {
                            val clazz = loader.loadClass(className)
                            if (!entityClass.isAssignableFrom(clazz)) return@forEach

                            val parents = (clazz.interfaces.toList() + listOfNotNull(clazz.superclass))
                                .filter { it != Any::class.java }
                                .map { it.simpleName }
                                .sorted()

                            val methods = clazz.declaredMethods
                                .filter { Modifier.isPublic(it.modifiers) && !it.isSynthetic && !it.isBridge }
                                .sortedWith(compareBy({ it.name }, { it.parameterTypes.joinToString(",") { p -> p.name } }))
                                .map { m ->
                                    val params = m.parameterTypes.joinToString(", ") { p -> p.simpleName }
                                    val deprecated = if (m.isAnnotationPresent(Deprecated::class.java)) " [DEPRECATED]" else ""
                                    "${m.returnType.simpleName} ${m.name}($params)$deprecated"
                                }

                            results += Entry(clazz.simpleName, clazz.name, parents, ancestors(clazz), methods)
                        } catch (_: Throwable) {
                        }
                    }
            }

            results.sortBy { it.name }

            outputDir.mkdirs()
            val outFile = File(outputDir, "entities.txt")
            outFile.bufferedWriter().use { w ->
                w.write("# paper-api version: $paperVersion\n")
                w.write("# ${results.size} types assignable to org.bukkit.entity.Entity\n\n")
                for (e in results) {
                    w.write("${e.name} (${e.qualifiedName})")
                    if (e.parents.isNotEmpty()) {
                        w.write(" extends ${e.parents.joinToString(", ")}")
                    }
                    w.write(":\n")
                    if (e.ancestors.size > e.parents.size) {
                        w.write("  ancestors: ${e.ancestors.joinToString(", ")}\n")
                    }
                    if (e.methods.isEmpty()) {
                        w.write("  (no declared methods)\n")
                    } else {
                        e.methods.forEach { w.write("  * $it\n") }
                    }
                    w.write("\n")
                }
            }
            logger.lifecycle("Entities report written to: ${outFile.absolutePath}")
        }
    }
}

tasks.build {
    dependsOn("generateBlockStatesReport", "generateEntitiesReport")
}
