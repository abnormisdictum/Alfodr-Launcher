import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Optional release key: keystore.properties with storeFile, storePassword, keyAlias and keyPassword.
val keystore = rootProject.file("keystore.properties").takeIf { it.exists() }?.let { file -> Properties().apply { file.inputStream().use(::load) } }

// Play Protect refuses to install an app from the web that can read texts or notifications. This builds an edition without both.
val minimal = providers.gradleProperty("withoutReadingTexts").isPresent

android {
    namespace = "launcher.app"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "app.locallauncher"
        minSdk = 29
        targetSdk = 37
        versionCode = providers.gradleProperty("versionCode").orNull?.toInt() ?: 1
        versionName = providers.gradleProperty("versionName").get()
        ndk { abiFilters += "arm64-v8a" }
        // Each edition updates itself to the newer one of its own kind, which the APK's name tells.
        buildConfigField("String", "EDITION", if (minimal) "\"minimal\"" else "\"full\"")
    }

    if (minimal) sourceSets["release"].manifest.srcFile("src/withoutReadingTexts/AndroidManifest.xml")

    signingConfigs {
        keystore?.let { key ->
            create("release") {
                storeFile = rootProject.file(key.getProperty("storeFile"))
                storePassword = key.getProperty("storePassword")
                keyAlias = key.getProperty("keyAlias")
                keyPassword = key.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    buildFeatures { compose = true; buildConfig = true }
    testOptions { unitTests.isIncludeAndroidResources = true }
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    lint {
        // Phones only: the speech engine is packed for 64-bit ARM alone, to keep the app small.
        disable += "ChromeOsAbiSupport"
        checkDependencies = true
    }
    packaging {
        // sherpa-onnx's C and C++ interfaces are for other languages; and its libraries come stripped.
        jniLibs.excludes += setOf("**/libsherpa-onnx-c-api.so", "**/libsherpa-onnx-cxx-api.so")
        jniLibs.keepDebugSymbols += "**/*.so"
    }
}

// The module knowledge has its add-on to SQLite only for phones too, and gets one for the computer that tests.
tasks.withType<Test>().configureEach {
    dependsOn(":modules:knowledge:unpackVecForTests")
    environment("LD_LIBRARY_PATH", rootDir.resolve("modules/knowledge/build/sqlite-vec-for-tests").path)
}

dependencies {
    implementation(project(":contracts"))
    rootDir.resolve("modules").listFiles { file -> file.isDirectory }!!.sorted().forEach { implementation(project(":modules:${it.name}")) }
    implementation("androidx.activity:activity-compose:1.13.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.sqlite:sqlite-bundled-jvm:2.7.1") // the module knowledge has its SQLite only for phones
}
