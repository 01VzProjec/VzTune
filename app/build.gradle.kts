plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.vztechcore.vztune"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.vztechcore.vztune"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }
    }

    signingConfigs {
        // Use a dedicated test key; never fall back to the official release key.
        create("testing") {
            storeFile = file(providers.environmentVariable("TESTING_KEYSTORE_PATH")
                .orElse("testing-keystore.jks").get())
            storePassword = providers.environmentVariable("TESTING_KEYSTORE_PASSWORD").orNull
            keyAlias = providers.environmentVariable("TESTING_KEY_ALIAS").orNull
            keyPassword = providers.environmentVariable("TESTING_KEY_PASSWORD").orNull
        }
        create("release") {
            storeFile = file("release-keystore.jks")
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = System.getenv("KEY_ALIAS")
            keyPassword = System.getenv("KEY_PASSWORD")
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            isDebuggable = true
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")
        }
        create("testingRelease") {
            initWith(getByName("release"))
            // Android library modules expose release, not testingRelease.
            matchingFallbacks += listOf("release")
            applicationIdSuffix = ".testing"
            versionNameSuffix = "-testing"
            isDebuggable = false
            // Start without shrinking to compare against Debug without introducing R8.
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.getByName("testing")
        }
    }

    compileOptions {
        // Required because :app depends on :data, and :data uses desugaring
        // (NewPipeExtractor). AGP requires every consumer of a desugared
        // library to also enable desugaring.
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    lint {
        warningsAsErrors = false
        abortOnError = true
        checkDependencies = true
        checkTestSources = false
    }
}

androidComponents {
    onVariants(selector().withBuildType("testingRelease")) { variant ->
        // Override only Testing APKs. Official and Debug version codes stay unchanged.
        val testingCode = providers.environmentVariable("TESTING_VERSION_CODE")
            .map { value ->
                val code = value.toIntOrNull()
                require(code != null && code in 1..2_100_000_000) {
                    "TESTING_VERSION_CODE must be an integer from 1 to 2100000000."
                }
                code
            }
        if (testingCode.isPresent) {
            variant.outputs.forEach { it.versionCode.set(testingCode) }
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("com.google.android.gms:play-services-auth:22.0.0")
    implementation(project(":core"))
    implementation(project(":data"))

    // Use the Compose BOM wherever Compose dependencies are declared.
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    androidTestImplementation(libs.androidx.compose.ui.test.junit4)

    // Declare Media3 directly because :data does not expose it to :app.
    implementation(libs.androidx.media3.hls)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.common)
    implementation(libs.androidx.media3.ui)
    // Activity + Navigation + Lifecycle
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    // Serialization
    implementation(libs.kotlinx.serialization.json)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    // Coil
    implementation(libs.coil.compose)

    // Coroutines
    implementation(libs.kotlinx.coroutines.android)

    // Palette
    implementation(libs.androidx.palette)

    // Reorderable lists
    implementation(libs.reorderable)

    // Enable desugaring in :app as well because it consumes :data.
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    // Tests
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}
