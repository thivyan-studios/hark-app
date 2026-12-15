import com.android.build.api.dsl.TestExtension
import com.android.build.api.variant.TestAndroidComponentsExtension

// Generates HARK's Baseline Profile: drives the app through launch and each tab on a connected
// phone, and records the code it runs. Nothing here ships in the app.
//   ./gradlew :app:generateBaselineProfile
// The profiling build is used because it's signed with the debug key and installs as its own
// app, so generating never clashes with whatever HARK install is already on the phone. The
// profile lists classes by name, which are the same in every build type.
plugins {
    alias(libs.plugins.android.test)
    alias(libs.plugins.androidx.baselineprofile)
}

configure<TestExtension> {
    namespace = "com.thivyanstudios.hark.baselineprofile"
    compileSdk = 37

    defaultConfig {
        minSdk = 28
        targetSdk = 37
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    targetProjectPath = ":app"

    // Matches the app's profiling build type, so the plugin can record from that build
    buildTypes {
        create("profiling") {
            matchingFallbacks += "release"
        }
    }
}

baselineProfile {
    // The phone plugged in over USB, rather than an emulator Gradle would manage
    useConnectedDevices = true
}

// Only the profiling variants: the release one can't be installed (release signing isn't set up
// here), and would replace the HARK already on the phone if it could
configure<TestAndroidComponentsExtension> {
    beforeVariants { variant ->
        variant.enable = variant.buildType?.contains("profiling", ignoreCase = true) == true
    }

    // Tells the generator which app to drive: the profiling build's ID
    // (com.thivyanstudios.hark.profiling). The plugin doesn't pass it by itself.
    onVariants { variant ->
        val artifactsLoader = variant.artifacts.getBuiltArtifactsLoader()
        variant.instrumentationRunnerArguments.put(
            "targetAppId",
            variant.testedApks.map { artifactsLoader.load(it)?.applicationId!! },
        )
    }
}

dependencies {
    implementation(libs.androidx.junit)
    implementation(libs.androidx.uiautomator)
    implementation(libs.androidx.benchmark.macro.junit4)
}
