plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

val releaseSigningInputs = mapOf(
    "RELEASE_KEYSTORE_PATH" to providers.environmentVariable("RELEASE_KEYSTORE_PATH").orNull,
    "RELEASE_KEYSTORE_PASSWORD" to providers.environmentVariable("RELEASE_KEYSTORE_PASSWORD").orNull,
    "RELEASE_KEY_ALIAS" to providers.environmentVariable("RELEASE_KEY_ALIAS").orNull,
    "RELEASE_KEY_PASSWORD" to providers.environmentVariable("RELEASE_KEY_PASSWORD").orNull
)
val hasReleaseSigningInput = releaseSigningInputs.values.any { !it.isNullOrBlank() }
val hasCompleteReleaseSigningInputs = releaseSigningInputs.values.all { !it.isNullOrBlank() }

if (hasReleaseSigningInput && !hasCompleteReleaseSigningInputs) {
    throw GradleException("Set all RELEASE_KEYSTORE_PATH, RELEASE_KEYSTORE_PASSWORD, RELEASE_KEY_ALIAS, and RELEASE_KEY_PASSWORD values to sign release APKs.")
}

val supportedAbis = listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")

android {
    namespace = "com.televault.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.televault.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasCompleteReleaseSigningInputs) {
            create("release") {
                storeFile = file(releaseSigningInputs.getValue("RELEASE_KEYSTORE_PATH")!!)
                storePassword = releaseSigningInputs.getValue("RELEASE_KEYSTORE_PASSWORD")
                keyAlias = releaseSigningInputs.getValue("RELEASE_KEY_ALIAS")
                keyPassword = releaseSigningInputs.getValue("RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (hasCompleteReleaseSigningInputs) {
                signingConfigs.getByName("release")
            } else {
                null
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
            applicationIdSuffix = ".debug"
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    splits {
        abi {
            isEnable = true
            reset()
            include(*supportedAbis.toTypedArray())
            isUniversalApk = false
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/*.version",
                "META-INF/DEPENDENCIES"
            )
        }
    }
}

tasks.register("copyReleaseApksToBuildOutput") {
    doLast {
        val outputDir = rootProject.file("build_output")
        outputDir.mkdirs()
        val apkDir = layout.buildDirectory.dir("outputs/apk/release").get().asFile
        val version = android.defaultConfig.versionName ?: "1.0.0"

        supportedAbis.forEach { abi ->
            val signedApk = File(apkDir, "app-$abi-release.apk")
            val unsignedApk = File(apkDir, "app-$abi-release-unsigned.apk")
            val apk = if (signedApk.exists()) signedApk else unsignedApk
            if (!apk.exists()) {
                throw GradleException("Expected release APK for ABI $abi at ${apk.absolutePath}")
            }

            val destination = File(outputDir, "TeleVault-v$version-$abi.apk")
            apk.copyTo(destination, overwrite = true)
            println("Copied ${apk.name} to ${destination.absolutePath} (${destination.length()} bytes)")
        }
    }
}

tasks.matching { it.name == "assembleRelease" }.configureEach {
    finalizedBy("copyReleaseApksToBuildOutput")
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:ui"))
    implementation(project(":core:data"))
    implementation(project(":core:crypto"))
    implementation(project(":core:telegram"))
    implementation(project(":core:media"))
    implementation(project(":core:classifier"))
    implementation(project(":core:work"))

    implementation(project(":feature:onboarding"))
    implementation(project(":feature:dashboard"))
    implementation(project(":feature:folders"))
    implementation(project(":feature:bots"))
    implementation(project(":feature:queue"))
    implementation(project(":feature:library"))
    implementation(project(":feature:backups"))
    implementation(project(":feature:settings"))

    // Serialization
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")

    // Compose
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    // Navigation & Lifecycle
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")

    // Splashscreen
    implementation("androidx.core:core-splashscreen:1.0.1")

    // Hilt
    implementation("com.google.dagger:hilt-android:2.52")
    ksp("com.google.dagger:hilt-android-compiler:2.52")
    implementation("androidx.hilt:hilt-navigation-compose:1.2.0")

    // WorkManager Hilt
    implementation("androidx.hilt:hilt-work:1.2.0")

    testImplementation("junit:junit:4.13.2")
}
