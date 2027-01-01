plugins {
    id("com.android.application")
}

android {
    namespace = "com.codexhook.xposed"
    compileSdk = 36

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    defaultConfig {
        applicationId = "com.codexhook.xposed"
        minSdk = 26
        targetSdk = 36
        versionCode = 19
        versionName = "0.4.13"
    }

    signingConfigs {
        getByName("debug") {
            storeFile = rootProject.file("debug.keystore")
            storeType = "PKCS12"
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
}

dependencies {
    compileOnly("io.github.libxposed:api:102.0.0")
}
