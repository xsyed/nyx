plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose)
    alias(libs.plugins.serialization)
}

android {
    namespace = "ca.scorptech.nyx"
    compileSdk = 37

    defaultConfig {
        applicationId = "ca.scorptech.nyx"
        minSdk = 36
        targetSdk = 37
        versionCode = 1
        versionName = "0.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    val staging = providers.gradleProperty("nyxStaging").orNull == "true"
    if (staging) {
        val folder = file(System.getProperty("user.home") + "/.android/nyx-staging")
        val host = folder.resolve("host").readText().trim()
        require(host.matches(Regex("""[a-z0-9][a-z0-9-]{0,62}\.ngrok-free\.(dev|app)""")))
        val testKey = signingConfigs.create("nyxStaging") {
            storeFile = folder.resolve("test.p12")
            storeType = "PKCS12"
            storePassword = folder.resolve("pass").readText().trim()
            keyPassword = storePassword
            keyAlias = "nyx-staging"
        }
        buildTypes.create("staging") {
            applicationIdSuffix = ".staging"
            signingConfig = testKey
            manifestPlaceholders["nyxTestHost"] = host
            buildConfigField("String", "NYX_ORIGIN", "\"https://$host\"")
            matchingFallbacks += "release"
        }
        if (providers.gradleProperty("nyxPixelTest").orNull == "true") {
            testBuildType = "staging"
            sourceSets.getByName("androidTest").setRoot("src/phoneTest")
        }
        sourceSets.getByName("testStaging").resources.directories.add("../android-plan/fixtures")
    }
    buildTypes {
        debug { applicationIdSuffix = ".debug" }
    }
    sourceSets {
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
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.compose.test)
    debugImplementation(libs.compose.test.manifest)
}

androidComponents {
    beforeVariants(selector().withBuildType("staging")) { variant ->
        variant.hostTests[com.android.build.api.variant.HostTestBuilder.UNIT_TEST_TYPE]?.enable = true
    }
}
