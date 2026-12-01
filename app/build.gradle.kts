plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

val buildPerAbiApks = providers.gradleProperty("paradise.abiSplits")
    .map(String::toBoolean)
    .orElse(false)

val releaseStoreFilePath = providers.environmentVariable("PARADISE_RELEASE_STORE_FILE").orNull
val releaseStorePassword = providers.environmentVariable("PARADISE_RELEASE_STORE_PASSWORD").orNull
val releaseKeyAlias = providers.environmentVariable("PARADISE_RELEASE_KEY_ALIAS").orNull
val releaseKeyPassword = providers.environmentVariable("PARADISE_RELEASE_KEY_PASSWORD").orNull
val releaseSigningValues = listOf(
    releaseStoreFilePath,
    releaseStorePassword,
    releaseKeyAlias,
    releaseKeyPassword,
)
val releaseSigningConfigured = releaseSigningValues.all { !it.isNullOrBlank() }
check(releaseSigningValues.all { it.isNullOrBlank() } || releaseSigningConfigured) {
    "Set all PARADISE_RELEASE_* environment variables or none of them"
}

android {
    namespace = "su.paradisevpn.android"
    compileSdk = 37

    defaultConfig {
        applicationId = "su.paradisevpn.android"
        minSdk = 26
        targetSdk = 37
        versionCode = 33
        versionName = "2.0.2"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    signingConfigs {
        if (releaseSigningConfigured) {
            create("release") {
                storeFile = file(requireNotNull(releaseStoreFilePath))
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    // AGP cannot build ABI splits and an App Bundle in the same invocation. Use
    // -Pparadise.abiSplits=true for direct-distribution APKs; bundleRelease stays standard.
    splits {
        abi {
            isEnable = buildPerAbiApks.get()
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
            isUniversalApk = false
        }
    }

    androidResources {
        generateLocaleConfig = true
    }

    // Paradise lets the user switch RU/EN inside the app. Keep both language
    // resources in every Play-delivered split so the switch also works after
    // installing an Android App Bundle without a Play Core language download.
    bundle {
        language {
            enableSplit = false
        }
    }

}

dependencies {
    val composeBom = platform(libs.compose.bom)
    implementation(composeBom)

    implementation(libs.activity.compose)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.haze)
    implementation(libs.haze.blur)
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("androidx.work:work-runtime-ktx:2.11.2")
    implementation(files("libs/libv2ray-paradise.aar"))

    debugImplementation(libs.compose.ui.tooling)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
}
