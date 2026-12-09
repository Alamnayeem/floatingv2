plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.floatingfriends"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.floatingfriends"
        minSdk = 30
        targetSdk = 34
        versionCode = 2
        versionName = "2.0.0"

        // Leave empty to run fully offline. Point this at your deployed backend
        // (for example https://your-worker.example.workers.dev) to enable the
        // remote catalog, premium orders and support updates.
        buildConfigField("String", "DEFAULT_BACKEND_URL", "\"\"")
        buildConfigField("String", "DEFAULT_CATALOG_URL", "\"\"")
        vectorDrawables.useSupportLibrary = true
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Signed with the debug key so GitHub Actions can produce an installable
            // release build with no secret files. Replace with your own keystore later.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        buildConfig = true
    }
    packaging {
        resources.excludes += setOf("META-INF/*.kotlin_module", "DebugProbesKt.bin")
    }
    lint {
        abortOnError = false
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.all { it.useJUnit() }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
