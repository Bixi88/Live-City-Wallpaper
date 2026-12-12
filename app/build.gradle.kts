plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "app.cityweather"
    compileSdk = 34

    defaultConfig {
        applicationId = "app.cityweather"
        minSdk = 26
        targetSdk = 34
        // il workflow GitHub passa il numero build (-PappVersion=N): è anche il numero della release (tag vN)
        val appVer = (project.findProperty("appVersion") as String?)?.toIntOrNull() ?: 1
        versionCode = appVer
        versionName = "1.$appVer"
    }

    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
