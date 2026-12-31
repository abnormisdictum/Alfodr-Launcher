plugins { id("com.android.library") }

val vec = configurations.create("vec")
val vecForTests = configurations.create("vecForTests")
val sqlite = configurations.create("sqlite")

dependencies {
    // An SQLite of the app's own: Android's can't take add-ons, and doesn't promise its newer text search (FTS5).
    implementation("androidx.sqlite:sqlite-bundled:2.7.1")
    testImplementation("androidx.sqlite:sqlite-bundled-jvm:2.7.1") // the same SQLite for the computer that tests
    vec("asg017:sqlite-vec:0.1.9:amalgamation@zip")
    vecForTests("asg017:sqlite-vec:0.1.9:loadable-linux-x86_64@tar.gz") // and the same add-on
    sqlite("rusqlite:rusqlite:v0.36.0@tar.gz") // only for its copy of SQLite's two header files
}

/** The add-on's source, and the header files of SQLite that it needs. */
val vecSource = layout.buildDirectory.dir("sqlite-vec")
val unpackVec = tasks.register<Sync>("unpackVec") {
    from(provider { zipTree(vec.singleFile) })
    from(provider { tarTree(resources.gzip(sqlite.singleFile)) }) {
        include("*/libsqlite3-sys/sqlite3/sqlite3.h", "*/libsqlite3-sys/sqlite3/sqlite3ext.h")
        eachFile { relativePath = RelativePath(true, name) }
        includeEmptyDirs = false
    }
    into(vecSource)
}
tasks.matching { it.name.startsWith("configureCMake") || it.name.startsWith("buildCMake") }.configureEach { dependsOn(unpackVec) }

/** The add-on for tests, where the system looks for it by the same name as on a phone. The app's tests use it too. */
val vecInTests = layout.buildDirectory.dir("sqlite-vec-for-tests")
val unpackVecForTests = tasks.register<Sync>("unpackVecForTests") {
    from(provider { tarTree(resources.gzip(vecForTests.singleFile)) }) { rename { "libvec0.so" } }
    into(vecInTests)
}
tasks.withType<Test>().configureEach {
    dependsOn(unpackVecForTests)
    environment("LD_LIBRARY_PATH", vecInTests.get().asFile.path)
}

android {
    ndkVersion = "29.0.14206865"
    defaultConfig {
        ndk { abiFilters += "arm64-v8a" }
        externalNativeBuild { cmake { arguments += listOf("-DVEC_DIR=${vecSource.get().asFile}", "-DCMAKE_BUILD_TYPE=Release"); targets += "vec0" } }
    }
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt"); version = "4.1.2" } }
}
