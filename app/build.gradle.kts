plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Release signing: a keystore from CI secrets if provided, otherwise the repo's sideload keystore
// (so every build can be installed over the previous one). See signing/README.md.
val envKeystore = System.getenv("SSHNELL_KEYSTORE")?.let { file(it) }?.takeIf { it.exists() }
val sideloadKeystore = rootProject.file("signing/sshnell-sideload.jks")

android {
    namespace = "app.sshnell"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.sshnell"
        minSdk = 26
        targetSdk = 35
        versionCode = (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1)
        versionName = "0.1.${System.getenv("GITHUB_RUN_NUMBER") ?: "0"}"
        vectorDrawables { useSupportLibrary = true }
    }

    signingConfigs {
        create("sshnell") {
            if (envKeystore != null) {
                storeFile = envKeystore
                storePassword = System.getenv("SSHNELL_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("SSHNELL_KEY_ALIAS")
                keyPassword = System.getenv("SSHNELL_KEY_PASSWORD")
            } else {
                storeFile = sideloadKeystore
                storePassword = "sshnell-sideload"
                keyAlias = "sshnell"
                keyPassword = "sshnell-sideload"
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("sshnell")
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

    implementation("com.hierynomus:sshj:0.39.0")
    implementation("org.bouncycastle:bcprov-jdk18on:1.78.1")
    implementation("org.bouncycastle:bcpkix-jdk18on:1.78.1")
    implementation("org.slf4j:slf4j-nop:2.0.13")

    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
}
