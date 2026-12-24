plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.guilherme.hermes"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.guilherme.hermes"
        minSdk = 29
        targetSdk = 35
        versionCode = 4
        versionName = "2.0"

        ndk {
            // only modern phones: keeps the app much smaller
            // the build machine's test phone (emulator) is x86_64
            abiFilters += if (project.hasProperty("emu")) listOf("x86_64") else listOf("arm64-v8a")
        }
    }

    signingConfigs {
        create("release") {
            storeFile = file("hermes.keystore")
            storePassword = "hermes2026"
            keyAlias = "hermes"
            keyPassword = "hermes2026"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    packaging {
        jniLibs {
            // required by youtubedl-android (python and ffmpeg ship as .so files)
            useLegacyPackaging = true
        }
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")  // org.json is only a stub in local tests
    val bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(bom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    implementation("io.coil-kt:coil-compose:2.7.0")                     // covers in the list
    implementation("androidx.media3:media3-transformer:1.5.1")         // exact cut + WhatsApp size
    implementation("androidx.media3:media3-effect:1.5.1")
    implementation("androidx.media3:media3-common:1.5.1")

    implementation("io.github.junkfood02.youtubedl-android:library:0.18.1")
    implementation("io.github.junkfood02.youtubedl-android:ffmpeg:0.18.1")
}
