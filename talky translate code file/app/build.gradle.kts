plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.dagger.hilt.android")
    id("kotlin-kapt")
    id("org.jetbrains.kotlin.plugin.compose")
}

kapt {
    correctErrorTypes = true
}

android {
    namespace = "com.example.offlinevoiceassistant"
    compileSdk = 34
    ndkVersion = "25.1.8937393"

    defaultConfig {
        applicationId = "com.example.offlinevoiceassistant"
        minSdk = 26
        targetSdk = 34
        versionCode = 2
        versionName = "1.0.1"

        // Configurable Whisper model URL so it can be overridden per build if needed.
        // Using Quantized Base (Q5_1) for the best balance of accuracy and 700ms latency.
        buildConfigField(
            "String",
            "WHISPER_MODEL_URL",
            "\"https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base-q5_1.bin\""
        )

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
        ndk {
            // 🚀 IMPORTANT: Only use architectures with available native libraries
            // Windows Emulators will use native ARM-to-X86 translation.
            abiFilters.add("arm64-v8a")
            abiFilters.add("armeabi-v7a")
        }
    }

    signingConfigs {
        create("release") {
            keyAlias = "my_key"
            keyPassword = "mypassword"
            storeFile = file("keystore.jks")
            storePassword = "mypassword"
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false 
        }
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    kotlinOptions {
        jvmTarget = "17"
        allWarningsAsErrors = false
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        jniLibs {
            // High-fidelity packaging: keep only the first instance of common libs
            // to avoid duplicates causing linker symbol errors during class loading.
            useLegacyPackaging = true
            pickFirsts.add("**/*.so")
        }
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
        ignoreWarnings = true
        checkDependencies = false
        error.add("UnusedResources")
        disable.add("AllowBackup")
        disable.add("IconMissingDensityFolder")
    }
}

dependencies {
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation(platform("androidx.compose:compose-bom:2024.04.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("com.google.android.material:material:1.11.0")
    
    // Lifecycle
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0")
    implementation("androidx.lifecycle:lifecycle-process:2.7.0")
    
    // Icons
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.material:material-icons-extended")

    // Navigation
    implementation("androidx.navigation:navigation-compose:2.7.7")

    // WorkManager
    implementation("androidx.work:work-runtime-ktx:2.9.0")

    // Permissions
    implementation("com.google.accompanist:accompanist-permissions:0.34.0")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.04.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    
    // Hilt Compatibility Fix: 2.52 for Kotlin 2.0 stability
    implementation("com.google.dagger:hilt-android:2.52")
    kapt("com.google.dagger:hilt-android-compiler:2.52")
    implementation("androidx.hilt:hilt-navigation-compose:1.2.0")

    // ML Kit Translation
    implementation("com.google.mlkit:translate:17.0.3")
    implementation("com.google.mlkit:language-id:17.0.6")

    // Kotlin Constraints: Forced 2.0.21 for build stability
    implementation(platform("org.jetbrains.kotlin:kotlin-bom:2.0.21"))
    constraints {
        implementation("org.jetbrains.kotlin:kotlin-stdlib:2.0.21")
    }

    // Play Services Coroutines (for .await())
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.8.1")

    // Room
    val roomVersion = "2.6.1"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    kapt("androidx.room:room-compiler:$roomVersion")

    // Java 11+ Desugaring
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.0.4")

    // OkHttp
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")

    // Whisper.cpp JNI - Offline Speech Recognition (GGML-Base)
    implementation("io.github.givimad:whisper-jni:1.7.1")
    implementation("com.getkeepsafe.relinker:relinker:1.4.5")

    // Google ML Kit - Offline Text Translation (single declaration — 17.0.2 above is canonical)
}


// Fix for "task 'testClasses' not found" error
tasks.register("testClasses") {
    dependsOn("testDebugUnitTest")
}
