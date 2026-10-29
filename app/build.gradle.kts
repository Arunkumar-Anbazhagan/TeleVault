plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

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

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("debug")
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
            include("armeabi-v7a", "arm64-v8a")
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

        val arm64Apk = File(apkDir, "app-arm64-v8a-release.apk")
        val armv7Apk = File(apkDir, "app-armeabi-v7a-release.apk")

        if (arm64Apk.exists()) {
            val dest = File(outputDir, "TeleVault-v$version-arm64-v8a.apk")
            arm64Apk.copyTo(dest, overwrite = true)
            println("Copied ${arm64Apk.name} to ${dest.absolutePath} (${dest.length()} bytes)")
        }
        if (armv7Apk.exists()) {
            val dest = File(outputDir, "TeleVault-v$version-armeabi-v7a.apk")
            armv7Apk.copyTo(dest, overwrite = true)
            println("Copied ${armv7Apk.name} to ${dest.absolutePath} (${dest.length()} bytes)")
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
