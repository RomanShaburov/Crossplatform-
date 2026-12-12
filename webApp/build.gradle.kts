import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import groovy.json.JsonOutput
import java.io.File
import java.net.URI
import java.security.MessageDigest

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

val workerBundle = project(":networkWorker").layout.buildDirectory.dir("dist/js/productionExecutable")
val copyNetworkWorker by tasks.registering(Copy::class) {
    dependsOn(":networkWorker:jsBrowserDistribution")
    from(workerBundle) { include("network-worker.js") }
    into(layout.buildDirectory.dir("generated/workerResources"))
}

val offlineWorker = layout.projectDirectory.file("src/offline/service-worker.js")
val distributions = layout.buildDirectory.dir("dist")
tasks.matching { it.name == "wasmJsBrowserDistribution" || it.name == "jsBrowserDistribution" }.configureEach {
    val target = name.removeSuffix("BrowserDistribution")
    val distribution = distributions.map { it.dir("$target/productionExecutable") }
    inputs.file(offlineWorker)
    doLast(WriteOfflineWorker(offlineWorker.asFile, distribution))
}

class WriteOfflineWorker(
    private val template: File,
    private val output: Provider<Directory>,
) : Action<Task> {
    override fun execute(task: Task) {
        val directory = output.get().asFile
        val files = directory.walkTopDown().filter {
            it.isFile && it.name != "service-worker.js" && it.extension != "map"
        }.sortedBy { it.relativeTo(directory).invariantSeparatorsPath }.toList()
        val digest = MessageDigest.getInstance("SHA-256")
        val paths = files.map { file ->
            val path = file.relativeTo(directory).invariantSeparatorsPath
            digest.update(path.toByteArray())
            digest.update(MessageDigest.getInstance("SHA-256").digest(file.readBytes()))
            "./" + URI(null, null, path, null).rawPath
        }
        val version = digest.digest().joinToString("") { "%02x".format(it) }
        directory.resolve("service-worker.js").writeText(
            template.readText()
                .replace("__BUILD_VERSION__", version)
                .replace("const assets = [];", "const assets = ${JsonOutput.toJson(paths)};"),
        )
    }
}

kotlin {
    js {
        browser()
        binaries.executable()
    }

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser()
        binaries.executable()
    }

    sourceSets {
        webMain { resources.srcDir(copyNetworkWorker.map { it.destinationDir }) }
        commonMain.dependencies {
            implementation(project(":shared"))

            implementation(libs.compose.ui)
        }
    }
}
