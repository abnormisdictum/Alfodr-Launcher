plugins { id("com.android.library") }

dependencies {
    implementation("org.jsoup:jsoup:1.24.1")
    // Bouncy Castle is only for PDFs that are locked with a certificate, and is five times as large as the rest.
    implementation("com.tom-roush:pdfbox-android:2.0.27.0") { exclude(group = "org.bouncycastle") }
}

android { defaultConfig { consumerProguardFiles("consumer-rules.pro") } }
