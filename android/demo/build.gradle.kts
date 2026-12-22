plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "dev.oenderg.librepods.ui"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "dev.oenderg.librepods.ui"
        minSdk = 33
        targetSdk = 37
        versionCode = 1
        versionName = "1.0-ui"
    }
    buildTypes {
        debug {
            // en-XA shows every text that is still hardcoded, see docs/fork/BUILDING.md
            isPseudoLocalesEnabled = true
        }
        release {
            // Never published; the debug key lets it install over earlier builds
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures {
        compose = true
    }

    lint {
        checkDependencies = false
        checkGeneratedSources = false
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation(project(":ui"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.hiddenapibypass)
}
