@file:Suppress("UnstableApiUsage")

import java.util.Properties
import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.variant.FilterConfiguration
import com.android.build.api.variant.ApplicationAndroidComponentsExtension

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
    alias(libs.plugins.androidx.room)
    alias(libs.plugins.aboutlibraries)
    alias(libs.plugins.androidx.baselineprofile)
}

// Read version properties
val versionPropertiesFile = file("version.properties")
if (!versionPropertiesFile.exists()) {
    throw GradleException("version.properties not found in ${versionPropertiesFile.absolutePath}")
}
val versionProperties = Properties()
versionPropertiesFile.inputStream().use {
    versionProperties.load(it)
}

val appVersionCode = versionProperties.getProperty("APP_VERSION_CODE", "1").toInt()
val appVersionName: String = versionProperties.getProperty("APP_VERSION_NAME", "0.1.0")

val enableAsan = project.findProperty("enableAsan") == "true"

// Release signing: read from keystore.properties in the project folder, which only exists on
// your own PC (it's gitignored, so the key and its passwords never reach GitHub). Copy
// keystore.properties.example to keystore.properties and fill it in. Without it, release
// builds come out unsigned, which is what CI and other people's machines get.
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) keystorePropertiesFile.inputStream().use { load(it) }
}
val hasReleaseSigning = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
    .all { !keystoreProperties.getProperty(it).isNullOrBlank() }

// Room writes a snapshot of the History database's layout to app/schemas/ on every build.
// Commit those files: they're the record of each database version, which Room needs to check
// (and later test) the migrations that keep people's History when the layout changes.
room {
    schemaDirectory("$projectDir/schemas")
}

// Open source licences: at build time the AboutLibraries plugin reads the licence each library
// publishes about itself, and bundles them for the Settings → Open Source Licences screen.
// Nothing is written by hand: the list is only what the libraries themselves supply.
aboutLibraries {
    collect {
        // Where a library's published details only link to its source code, also read the
        // licence file from that project's own GitHub repository
        fetchRemoteLicense = true
    }
}

configure<ApplicationExtension> {
    namespace = "com.thivyanstudios.hark"
    compileSdk = 37

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    defaultConfig {
        applicationId = "com.thivyanstudios.hark"
        minSdk = 28
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Default status for debug builds
        buildConfigField("String", "BUILD_STATUS", "\"Release-Candidate\"")

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
        
        externalNativeBuild {
            cmake {
                arguments("-DANDROID_STL=c++_shared")
                if (enableAsan) {
                    arguments("-DENABLE_ASAN=ON")
                    cppFlags("-fsanitize=address", "-fno-omit-frame-pointer")
                }
            }
        }
    }

    buildTypes {
        debug {
            if (enableAsan) {
                // ASan requires debuggable to be true for wrap.sh to work
                isDebuggable = true
                signingConfig = signingConfigs.getByName("debug")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // For builds from the MAIN branch
            buildConfigField("String", "BUILD_STATUS", "\"Stable-Release\"")
            // Signed with your release key when keystore.properties is set up (see the top)
            if (hasReleaseSigning) signingConfig = signingConfigs.getByName("release")
        }
        // For judging speed and smoothness: built exactly like release (optimised, not debuggable,
        // which makes Compose far faster than a debug build) but signed with the debug key, so it
        // installs without your release keystore. Installs alongside HARK as a separate app.
        //   ./gradlew installProfiling
        create("profiling") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            applicationIdSuffix = ".profiling"
            matchingFallbacks += "release"
        }
        create("beta") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            // For builds from the BETA branch
            buildConfigField("String", "BUILD_STATUS", "\"Pre-Release\"")
        }
    }

    packaging {
        // Sherpa-ONNX's Android library also carries its macOS and Windows builds (~114 MB),
        // which Android can never load. Its Android libraries come in lib/ and are kept.
        resources {
            excludes += "sherpa-onnx/native/**"
        }
        jniLibs {
            if (enableAsan) {
                useLegacyPackaging = true
                keepDebugSymbols.add("**/*.so")
            }
        }
    }

    sourceSets {
        getByName("debug") {
            if (enableAsan) {
                jniLibs.srcDirs("src/debug/asanJniLibs")
                resources.srcDirs("src/debug/asanResources")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        viewBinding = false
        compose = true
        buildConfig = true
        prefab = true // Needed for Oboe
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

// Debug-only screens (Settings → Development) live in src/debug; every other build gets the
// empty stand-ins in src/nonDebug, so none of that code or text ships. Done per variant so it
// also covers the build types the Baseline Profile plugin adds (nonMinifiedRelease and so on).
configure<ApplicationAndroidComponentsExtension> {
    onVariants { variant ->
        if (variant.buildType != "debug") {
            variant.sources.kotlin?.addStaticSourceDirectory("src/nonDebug/java")
        }
    }
}

// Baseline Profile: a list of the code HARK runs at launch and on each tab, compiled ahead of
// time when the app is installed, so the first launch and the first visit to each tab aren't
// slowed by code running uncompiled. One profile, in src/main, used by every build type.
// To regenerate it (phone connected, about 5 minutes):
//   ./gradlew :app:generateBaselineProfile
// It's recorded from the profiling build: that's signed with the debug key and installs as its
// own app, so it never replaces (or clears) the HARK already on the phone.
baselineProfile {
    // Only when asked to: not on every release build
    automaticGenerationDuringBuild = false
    variants {
        create("profiling") {
            from(project(":baselineprofile"))
            // Saved to src/main, so every build type uses it
            mergeIntoMain = true
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    // Installs the Baseline Profile on phones that didn't get the app from the Play Store
    implementation(libs.androidx.profileinstaller)
    // AppCompat is needed for Theme.Material3.DayNight.NoActionBar
    implementation(libs.androidx.appcompat)
    // Material is needed for Material3 themes in XML
    implementation(libs.material)
    
    // Lifecycle
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.process)
    
    // Compose
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.haze)
    implementation(libs.haze.blur)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    // DataStore
    implementation(libs.androidx.datastore.preferences)

    // Room
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Splash Screen
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.aboutlibraries.compose.m3)
    
    // Networking
    implementation(libs.okhttp)
    
    // Oboe
    implementation(libs.oboe)

    // Sherpa-ONNX STT
    implementation("com.github.k2-fsa:sherpa-onnx:v1.13.7") {
        exclude(group = "com.github.k2-fsa.sherpa-onnx", module = "sherpa-onnx-jvm")
    }

    testImplementation(libs.junit)
    testImplementation(libs.turbine)
    testImplementation(libs.mockito.kotlin)
    testImplementation(libs.kotlinx.coroutines.test)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}
