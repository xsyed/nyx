plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose)
    alias(libs.plugins.serialization)
}

val emulatorTest = providers.gradleProperty("nyxEmulatorTest").orNull == "true"
if (emulatorTest) layout.buildDirectory.set(layout.projectDirectory.dir("build/emulator"))

android {
    namespace = "ca.scorptech.nyx"
    compileSdk = 37

    defaultConfig {
        applicationId = "ca.scorptech.nyx"
        minSdk = 36
        targetSdk = 37
        versionCode = 2
        versionName = "0.2"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    val staging = providers.gradleProperty("nyxStaging").orNull == "true"
    val pixelTest = providers.gradleProperty("nyxPixelTest").orNull == "true"
    require(!emulatorTest || (!staging && !pixelTest)) { "Choose either emulator or supervised staging." }
    if (staging || emulatorTest) {
        val folder = file(System.getProperty("user.home") + "/.android/nyx-staging")
        val host = if (emulatorTest) "nyx-emulator.invalid" else folder.resolve("host").readText().trim().also {
            require(it.matches(Regex("""[a-z0-9][a-z0-9-]{0,62}\.ngrok-free\.(dev|app)""")))
        }
        val testKey = if (emulatorTest) signingConfigs.getByName("debug") else signingConfigs.create("nyxStaging") {
            storeFile = folder.resolve("test.p12")
            storeType = "PKCS12"
            storePassword = folder.resolve("pass").readText().trim()
            keyPassword = storePassword
            keyAlias = "nyx-staging"
        }
        buildTypes.create("staging") {
            applicationIdSuffix = if (emulatorTest) ".staging.emulator" else ".staging"
            signingConfig = testKey
            manifestPlaceholders["nyxTestHost"] = host
            manifestPlaceholders["nyxVerifyLinks"] = !emulatorTest
            buildConfigField("String", "NYX_ORIGIN", "\"https://$host\"")
            matchingFallbacks += "release"
        }
        if (pixelTest || emulatorTest) {
            testBuildType = "staging"
            sourceSets.getByName("androidTest").setRoot("src/phoneTest")
            if (emulatorTest) {
                sourceSets.getByName("androidTest").assets.directories.add("../android-plan/fixtures")
            }
        }
        sourceSets.getByName("testStaging").resources.directories.add("../android-plan/fixtures")
    }
    buildTypes {
        debug { applicationIdSuffix = ".debug" }
        release {
            manifestPlaceholders["nyxTestHost"] = "scorptech.ca"
            manifestPlaceholders["nyxVerifyLinks"] = true
            buildConfigField("String", "NYX_ORIGIN", "\"https://scorptech.ca\"")
        }
    }
    sourceSets {
        getByName("release") {
            kotlin.directories.add("src/staging/java")
            manifest.srcFile("src/staging/AndroidManifest.xml")
        }
        val fixtures = "../android-plan/fixtures"
        getByName("debug").assets.directories.add(fixtures)
        getByName("testDebug").resources.directories.add(fixtures)
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.foundation)
    implementation(libs.compose.icons)
    implementation(libs.activity)
    implementation(libs.lifecycle.runtime)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.navigation)
    implementation(libs.biometric)
    implementation(libs.appauth)
    implementation(libs.retrofit)
    implementation(libs.retrofit.json)
    implementation(libs.okhttp)
    implementation(libs.serialization.json)
    implementation(libs.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.mockwebserver)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.androidx.runner)
    // Both test variants run on the physical Pixel. Compose's older transitive
    // Espresso calls InputManager.getInstance(), which is missing there.
    androidTestImplementation(libs.androidx.espresso)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.compose.test)
    debugImplementation(libs.compose.test.manifest)
}

androidComponents {
    beforeVariants { variant ->
        if (variant.buildType !in setOf("staging", "release")) return@beforeVariants
        variant.hostTests[com.android.build.api.variant.HostTestBuilder.UNIT_TEST_TYPE]?.enable = true
    }
}
