plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Version: versionName comes from gradle.properties (sshnell.versionName); versionCode is the number of commits on
// the built branch + 100 (above the old run-number codes), so it only ever goes up (Play rejects re-used codes). CI checks out full history for this.
val gitCommitCount: Int? = runCatching {
    val p = ProcessBuilder("git", "rev-list", "--count", "HEAD").directory(rootDir).redirectErrorStream(true).start()
    p.inputStream.bufferedReader().readText().trim().toInt().also { p.waitFor() }
}.getOrNull()
val baseVersionName = (findProperty("sshnell.versionName") as String?) ?: "1.0.0"
val isPlayRelease = System.getenv("SSHNELL_PLAY_RELEASE") == "true"

// Release signing: a keystore from the environment (the Play upload key in release.yml, or the sideload key in
// build.yml), else a local signing/sshnell-sideload.jks, else the debug key. Play builds need the upload key.
val envKeystore = System.getenv("SSHNELL_KEYSTORE")?.let { file(it) }?.takeIf { it.exists() }
// Not in git (the repo is public): keep your personal sideload key here locally, or pass it via SSHNELL_KEYSTORE.
val localSideloadKeystore = rootProject.file("signing/sshnell-sideload.jks")

android {
    namespace = "app.sshnell"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.gauravk.sshnell"
        minSdk = 26
        targetSdk = 36
        versionCode = System.getenv("SSHNELL_VERSION_CODE")?.toIntOrNull() ?: (100 + (gitCommitCount ?: 0))
        versionName = if (isPlayRelease) baseVersionName else "$baseVersionName-build.${System.getenv("GITHUB_RUN_NUMBER") ?: "local"}"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }
    }

    signingConfigs {
        if (envKeystore != null) create("sshnell") {
            storeFile = envKeystore
            storePassword = System.getenv("SSHNELL_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("SSHNELL_KEY_ALIAS")
            keyPassword = System.getenv("SSHNELL_KEY_PASSWORD")
        } else if (localSideloadKeystore.exists()) create("sshnell") {
            if (isPlayRelease) throw GradleException(
                "Play release builds must be signed with your upload key (SSHNELL_KEYSTORE...). See signing/README.md."
            )
            storeFile = localSideloadKeystore
            storePassword = System.getenv("SSHNELL_KEYSTORE_PASSWORD") ?: "sshnell-sideload"
            keyAlias = System.getenv("SSHNELL_KEY_ALIAS") ?: "sshnell"
            keyPassword = System.getenv("SSHNELL_KEY_PASSWORD") ?: "sshnell-sideload"
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = false
            // Without a keystore (e.g. a fork building from source) release builds fall back to the debug key.
            signingConfig = signingConfigs.findByName("sshnell")
                ?: if (isPlayRelease) throw GradleException("No upload keystore configured. See signing/README.md.")
                else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*",
                "META-INF/versions/9/OSGI-INF/MANIFEST.MF", "META-INF/INDEX.LIST",
                "META-INF/*.kotlin_module", "META-INF/AL2.0", "META-INF/LGPL2.1",
                "META-INF/BCKEY.*", "META-INF/BC*.SF", "META-INF/BC*.DSA"
            )
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-service:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.annotation:annotation:1.9.1")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.glance:glance-material3:1.1.1")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    implementation("com.android.billingclient:billing:8.3.0")
    // Billing pulls in an old androidx.fragment; ActivityResult APIs need 1.3+.
    implementation("androidx.fragment:fragment-ktx:1.8.5")

    implementation("com.hierynomus:sshj:0.39.0")
    implementation("org.bouncycastle:bcprov-jdk18on:1.78.1")
    implementation("org.bouncycastle:bcpkix-jdk18on:1.78.1")
    implementation("org.slf4j:slf4j-nop:2.0.13")

    debugImplementation("androidx.compose.ui:ui-tooling")
    // androidx.test runner 1.6 needs tracing 1.1+; the app would otherwise ship 1.0 and the test process crashes.
    debugImplementation("androidx.tracing:tracing:1.2.0")
    testImplementation("junit:junit:4.13.2")

    // Store screenshots (see .github/workflows/screenshots.yml and app/src/androidTest).
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
}
