import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.room)
}

// Release signing: the upload key's properties file lives outside the repo (never commit it).
// Default: ~/.keystores/accuratemoneytracker/signing.properties; CI can point AMT_SIGNING_PROPERTIES elsewhere.
val signingFile = file(
    System.getenv("AMT_SIGNING_PROPERTIES")
        ?: "${System.getProperty("user.home")}/.keystores/accuratemoneytracker/signing.properties"
)
val signingProps = Properties().apply { if (signingFile.isFile) signingFile.inputStream().use { load(it) } }
val hasUploadKey = listOf("storeFile", "storePassword", "keyAlias", "keyPassword").all { !signingProps.getProperty(it).isNullOrBlank() }

android {
    // In-app language switching needs every language in the base APK, so no language splits.
    bundle { language { enableSplit = false } }

    namespace = "com.androidwalesir.accuratemoneytracker"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.androidwalesir.accuratemoneytracker"
        minSdk = 29
        targetSdk = 37
        versionCode = 17
        versionName = "0.2.15"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Each UI test starts from a clean install (Hilt singletons hold DataStore/Room in memory).
        testInstrumentationRunnerArguments["clearPackageData"] = "true"
        // Reading bank messages. Everything about it is hidden where it's false.
        buildConfigField("boolean", "DETECTION", "true")
        buildConfigField("boolean", "UPDATES", "false")
    }

    flavorDimensions += "distribution"
    productFlavors {
        create("play") {
            dimension = "distribution"
        }
        create("foss") {
            dimension = "distribution"
            applicationIdSuffix = ".foss"
            versionNameSuffix = "-foss"
        }
        // For downloads from GitHub: no notification access and no SMS, because Play Protect blocks apps that declare
        // them when they are opened from a browser, chat or file manager. Same package as play, so it updates it.
        create("github") {
            dimension = "distribution"
            versionNameSuffix = "-github"
            buildConfigField("boolean", "DETECTION", "false")
            // Nothing updates a downloaded APK by itself, so this edition looks for new releases.
            buildConfigField("boolean", "UPDATES", "true")
        }
    }

    signingConfigs {
        if (hasUploadKey) create("upload") {
            storeFile = file(signingProps.getProperty("storeFile"))
            storePassword = signingProps.getProperty("storePassword")
            keyAlias = signingProps.getProperty("keyAlias")
            keyPassword = signingProps.getProperty("keyPassword")
        }
    }

    buildTypes {
        debug {
            // Its own package, name and icon colour (src/debug), so it installs next to the signed app.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            // The upload key when its properties file exists; otherwise the debug key, so the
            // release build still runs on other machines (such builds must never be published).
            signingConfig = if (hasUploadKey) signingConfigs.getByName("upload") else {
                logger.warn("Release build signed with the DEBUG key: no upload key at $signingFile")
                signingConfigs.getByName("debug")
            }
            optimization {
                enable = true
            }
            proguardFile("proguard-rules.pro")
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
    androidResources {
        generateLocaleConfig = true
        // Only the languages the app speaks: Google's libraries bring texts in 70 more. On a phone set to one of those the date
        // picker spoke it and the rest was English, and Android ignored the user's second language even if the app has it.
        // With "English" chosen in the app it even took their test language, whose texts are full of invisible characters.
        localeFilters += "en"
        localeFilters += file("src/main/res").list().orEmpty().mapNotNull { Regex("values-([a-z]{2,3}(-r[A-Z]{2})?)").matchEntire(it)?.groupValues?.get(1) }
    }
    lint {
        // A translation may be incomplete: what it lacks is shown in English (docs/TRANSLATING.md, LanguagesTest).
        disable += "MissingTranslation"
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        execution = "ANDROIDX_TEST_ORCHESTRATOR"
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.adaptive.navigation.suite)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.vico.compose.m3)
    implementation(libs.glance.appwidget)
    implementation(libs.glance.material3)
    implementation(libs.lottie)
    implementation(libs.zxing.core)
    implementation(libs.androidx.biometric)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    // Phase 6: statement import (PDF) and the optional on-device AI engine.
    implementation(libs.pdfbox.android)
    implementation(libs.litertlm.android)
    "playImplementation"(libs.play.services.auth)

    testImplementation(libs.junit)
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.room.testing)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.room.testing)
    androidTestUtil(libs.androidx.test.orchestrator)
    androidTestUtil(libs.androidx.test.services)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
