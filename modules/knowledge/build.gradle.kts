plugins { id("com.android.library") }

dependencies {
    // An SQLite of the app's own: Android's can't take add-ons, and doesn't promise its newer text search (FTS5).
    implementation("androidx.sqlite:sqlite-bundled:2.7.1")
    testImplementation("androidx.sqlite:sqlite-bundled-jvm:2.7.1") // the same SQLite for the computer that tests
}
