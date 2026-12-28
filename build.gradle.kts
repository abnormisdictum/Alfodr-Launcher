import com.android.build.api.dsl.LibraryExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinBaseExtension
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask

plugins {
    id("com.android.application") version "9.5.3" apply false
    id("com.android.library") version "9.5.3" apply false
    id("org.jetbrains.kotlin.jvm") version "2.4.21" apply false // sets the version of Kotlin that every module is built with
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
}

// What every module shares, so that a module's own build file only says what is special about it.
subprojects {
    pluginManager.withPlugin("com.android.library") {
        extensions.configure<LibraryExtension> {
            namespace = "launcher.${project.name}"
            compileSdk { version = release(37) { minorApiLevel = 2 } }
            defaultConfig { minSdk = 29 }
            testOptions { unitTests.isIncludeAndroidResources = true }
        }
        dependencies {
            "testImplementation"("org.robolectric:robolectric:4.18.1")
            // Android's own code, as it is on the oldest Android the app runs on. Without it the tests would meet empty stand-ins for org.json.
            "testImplementation"("org.robolectric:android-all:10-robolectric-5803371")
        }
    }
    if (path.startsWith(":modules:")) afterEvaluate {
        dependencies {
            "implementation"(project(":contracts"))
            "testImplementation"("junit:junit:4.13.2")
            "testImplementation"("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
        }
    }
    afterEvaluate { extensions.findByType<KotlinBaseExtension>()?.jvmToolchain(21) }
    // The tests steer time with a part of coroutines that is still marked as experimental.
    tasks.withType<KotlinCompilationTask<*>>().matching { "UnitTest" in it.name || it.name == "compileTestKotlin" }.configureEach { compilerOptions.optIn.add("kotlinx.coroutines.ExperimentalCoroutinesApi") }
}

/** Fails the build when the code breaks one of the project's rules that a machine can check. */
val checkRules = tasks.register("checkRules") {
    val modules = fileTree("modules") { include("*/src/main/**/*.kt", "*/build.gradle.kts"); exclude("**/build/**") }
    val app = fileTree("app/src/main") { include("**/*.kt") }
    val contracts = fileTree("contracts/src/main") { include("**/*.kt") }
    val root = rootDir
    inputs.files(modules, app, contracts)
    doLast {
        val network = Regex("""java\.net\.(?!URI\b|URLEncoder\b)|javax\.net|openConnection|openStream\(|android\.net\.(http|wifi|Network)|android\.webkit|okhttp|io\.ktor|DownloadManager|java\.nio\.channels\.\w*Socket""")
        val wrong = (modules + app + contracts).flatMap { file ->
            val path = file.relativeTo(root).invariantSeparatorsPath
            val text = file.readText()
            listOfNotNull(
                "$path opens a connection: only modules/connection may.".takeIf { network.containsMatchIn(text) && !path.startsWith("modules/connection/") },
                "$path uses another module: modules may only use contracts.".takeIf { path.endsWith("build.gradle.kts") && "project(" in text },
            )
        }
        check(wrong.isEmpty()) { wrong.joinToString("\n") }
    }
}
subprojects { tasks.matching { it.name == "check" || it.name == "preBuild" }.configureEach { dependsOn(checkRules) } }
