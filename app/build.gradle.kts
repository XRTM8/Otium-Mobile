import com.android.build.api.variant.FilterConfiguration

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val versionMajor = 3
val versionMinor = 11
val versionPatch = 6
val baseVersionCode = (versionMajor * 1_000_000) + (versionMinor * 10_000) + (versionPatch * 100)
val appVersionName = "$versionMajor.$versionMinor.$versionPatch"

android {
    namespace = "com.otium.lab"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.otium.lab"
        minSdk = 26
        targetSdk = 35
        versionCode = baseVersionCode
        versionName = appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            val keystoreFile = file("signing/otium-lab.jks")
            val storePass = System.getenv("ANDROID_KEYSTORE_PASSWORD")
            val alias = System.getenv("ANDROID_KEY_ALIAS")
            val keyPass = System.getenv("ANDROID_KEY_PASSWORD")
            val hasReleaseSigning = keystoreFile.exists() &&
                !storePass.isNullOrBlank() &&
                !alias.isNullOrBlank() &&
                !keyPass.isNullOrBlank()

            if (hasReleaseSigning) {
                storeFile = keystoreFile
                storePassword = storePass
                keyAlias = alias
                keyPassword = keyPass
            } else {
                val buildingReleasePackage = gradle.startParameter.taskNames.any {
                    it.contains("assembleRelease", ignoreCase = true) ||
                        it.contains("bundleRelease", ignoreCase = true) ||
                        it.contains("publishRelease", ignoreCase = true)
                }
                if (buildingReleasePackage) {
                    throw GradleException(
                        "Release signing credentials missing: expected app/signing/otium-lab.jks and ANDROID_KEYSTORE_PASSWORD/ANDROID_KEY_ALIAS/ANDROID_KEY_PASSWORD."
                    )
                }
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a")
            isUniversalApk = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

// Monotonic versionCode per ABI to ensure arm64-v8a is preferred on 64-bit devices
androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            val abi = output.filters.find { it.filterType == FilterConfiguration.FilterType.ABI }?.identifier
            val abiOffset = when (abi) {
                "arm64-v8a" -> 2
                else -> 1 // Universal APK
            }
            output.versionCode.set(baseVersionCode + abiOffset)
        }
    }
}

dependencies {
    implementation(project(":shared-design"))
    implementation(project(":shared-protocol"))
    implementation(project(":shared-core"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)

    // PDFBox Android (Offline Text Extraction & Positioning)
    implementation(libs.pdfbox.android)

    // Network & In-App Updater
    implementation(libs.okhttp)
    implementation(libs.zxing.android.embedded)
    implementation(libs.kotlinx.coroutines.android)

    // Performance & Ahead-of-Time (AOT) Baseline Profile Execution
    implementation(libs.androidx.profileinstaller)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)

    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.junit)

    debugImplementation(libs.androidx.ui.tooling)
}
