plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.ihernux.a55opti"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.ihernux.a55opti"
        minSdk = 29
        targetSdk = 36
        versionCode = 20
        versionName = "0.11.0"
    }

    signingConfigs.create("release") {
        fun secret(name: String) = providers.gradleProperty(name).orElse(providers.environmentVariable(name)).orNull
        storeFile = secret("A55_RELEASE_STORE_FILE")?.let { file(it) }
        storePassword = secret("A55_RELEASE_STORE_PASSWORD")
        keyAlias = secret("A55_RELEASE_KEY_ALIAS")
        keyPassword = secret("A55_RELEASE_KEY_PASSWORD")
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
        aidl = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.coroutines.android)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.haze)

    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)

    testImplementation(libs.junit)

    debugImplementation(libs.compose.ui.tooling)
}

tasks.matching { it.name == "validateSigningRelease" || it.name == "packageRelease" || it.name == "signReleaseBundle" }.configureEach {
    doFirst {
        val config = android.signingConfigs.getByName("release")
        check(config.storeFile?.isFile == true && config.storeFile?.name != "debug.keystore" &&
            listOf(config.storePassword, config.keyAlias, config.keyPassword).none { it.isNullOrBlank() }) {
            "Configure A55_RELEASE_* with a separate private release keystore."
        }
    }
}
