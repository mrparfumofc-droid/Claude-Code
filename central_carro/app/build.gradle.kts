import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    // Fotos das telas no PC, sem emulador (só nos testes; não entra no APK)
    id("app.cash.paparazzi") version "1.3.5"
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}

val keyProps = Properties()
val keyFile = rootProject.file("key.properties")
if (keyFile.exists()) {
    keyFile.inputStream().use { keyProps.load(it) }
}

android {
    namespace = "com.jgcompany.central"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.jgcompany.central"
        // Centrais multimídia chinesas costumam vir com Android 6 a 13.
        minSdk = 23
        targetSdk = 34
        versionCode = (System.getenv("BUILD_NUMBER") ?: "1").toInt()
        versionName = "1." + (System.getenv("BUILD_NUMBER") ?: "0")
    }

    signingConfigs {
        if (keyFile.exists()) {
            create("release") {
                storeFile = file(keyProps.getProperty("storeFile"))
                storePassword = keyProps.getProperty("storePassword")
                keyAlias = keyProps.getProperty("keyAlias")
                keyPassword = keyProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (keyFile.exists()) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}
