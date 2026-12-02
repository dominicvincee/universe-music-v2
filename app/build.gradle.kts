plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.universe.music"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.universe.music"
        minSdk = 26
        targetSdk = 36
        versionCode = 10
        versionName = "0.7.1"
    }

    buildFeatures { compose = true }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1,INDEX.LIST,DEPENDENCIES}"
    }
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.5")
    testImplementation("junit:junit:4.13.2")

    // Dua sumber musik
    implementation("com.github.MetrolistGroup.innertubex:innertubex:v0.13.2")
    implementation("com.github.teamnewpipe:NewPipeExtractor:v0.27.1")

    // Download Music: pure-Java LAME encoder for genuine MP3 conversion
    implementation("de.sciss:jump3r:1.0.5")

    implementation("io.ktor:ktor-client-okhttp:3.6.1")
    implementation("com.squareup.okhttp3:okhttp:5.5.1")

    // Firebase Authentication + Firestore (per-account Recap with offline cache)
    implementation(platform("com.google.firebase:firebase-bom:35.0.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")

    implementation(platform("androidx.compose:compose-bom:2026.06.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.12.0")
    implementation("io.coil-kt.coil3:coil-compose:3.6.3")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.6.3")

    implementation("androidx.media3:media3-exoplayer:1.12.0-beta01")
    implementation("androidx.media3:media3-session:1.12.0-beta01")
}
