plugins { id("com.android.application") }

android {
    namespace = "name.bhw.kvaesitso.rooms"
    // Required by the plugin SDK.
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    buildToolsVersion = "36.1.0"

    defaultConfig {
        applicationId = "name.bhw.kvaesitso.rooms"
        minSdk = 31
        targetSdk = 36
        versionCode = 2
        versionName = "1.1"
    }

    signingConfigs {
        // Given by .github/workflows/release.yml. Other builds get the local debug key.
        System.getenv("RELEASE_KEYSTORE")?.let { keystore ->
            create("release") {
                storeFile = file(keystore)
                storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
                keyAlias = "release"
                keyPassword = storePassword
            }
        }
    }

    buildTypes {
        // Not debuggable, so adb cannot read the access token out of the app's data.
        release { signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug") }
    }

    testOptions { unitTests.isIncludeAndroidResources = true }
}

dependencies {
    implementation("de.mm20.launcher2:plugin-sdk:2.3.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.10.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16")
    // What Kvaesitso loads thumbnails with.
    testImplementation("io.coil-kt:coil:2.7.0")
    testImplementation("io.coil-kt:coil-svg:2.7.0")
}
