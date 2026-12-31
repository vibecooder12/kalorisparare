import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// The key that signs a release is never in git. Its four parts come from keystore.properties in the project's
// folder, or from the environment (README.md shows both). Without a key the release build is left unsigned.
val keystoreProperties = Properties().apply {
    providers.fileContents(rootProject.layout.projectDirectory.file("keystore.properties")).asText.orNull
        ?.let { load(it.reader()) }
}
val releaseKey: Map<String, String> = mapOf(
    "storeFile" to "KALORI_KEYSTORE",
    "storePassword" to "KALORI_KEYSTORE_PASSWORD",
    "keyAlias" to "KALORI_KEY_ALIAS",
    "keyPassword" to "KALORI_KEY_PASSWORD",
).mapNotNull { (property, variable) ->
    val value = keystoreProperties.getProperty(property) ?: providers.environmentVariable(variable).orNull
    value?.trim()?.takeIf { it.isNotEmpty() }?.let { property to it }
}.toMap()
require(releaseKey.isEmpty() || releaseKey.size == 4) {
    "The release key is incomplete. Given: ${releaseKey.keys.joinToString()}. " +
        "Needed: storeFile, storePassword, keyAlias and keyPassword, or none of them for an unsigned build."
}

android {
    namespace = "com.kalorisparare.app"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.kalorisparare.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 10
        versionName = "1.3.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (releaseKey.isNotEmpty()) {
            create("release") {
                storeFile = rootProject.file(releaseKey.getValue("storeFile"))
                storePassword = releaseKey.getValue("storePassword")
                keyAlias = releaseKey.getValue("keyAlias")
                keyPassword = releaseKey.getValue("keyPassword")
            }
        }
    }

    buildTypes {
        // Debug and release share the application ID, so that either can update the other on a phone: the diary
        // belongs to the ID, and Android only asks that both are signed with the same key.
        release {
            // R8 removes the code that is never used and renames and optimizes the rest; unused resources go too.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    // The user can choose the app's language, so every language stays in what is installed.
    bundle { language { enableSplit = false } }

    buildFeatures {
        compose = true
    }

    androidResources {
        // Lets the user pick the app language in Android's per-app language settings.
        generateLocaleConfig = true
        localeFilters += listOf("en", "sv")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

android.sourceSets.getByName("androidTest").assets.directories.add("$projectDir/schemas")

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.material3.adaptive.navigation.suite)
    implementation(libs.compose.material.icons)
    implementation(libs.core.ktx)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.navigation3)
    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)
    // Navigation keys and form drafts are saved as text when Android puts the app away.
    implementation(libs.serialization.json)
    implementation(libs.datastore.preferences)
    implementation(libs.coroutines.android)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.zxingcpp)

    constraints {
        // Tests run with the app's version of this library, and room-testing needs at least this one.
        implementation(libs.serialization.core)
    }

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    // Android's own JSON classes are only stubs in local unit tests.
    testImplementation(libs.json)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.espresso)
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.coroutines.test)
    androidTestImplementation(libs.room.testing)
    // The empty activity that screen tests draw in. It is only part of debug builds.
    debugImplementation(libs.compose.ui.test.manifest)
}
