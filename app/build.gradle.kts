import java.util.Properties

plugins {
    id("com.android.application")
}

// Yayın imzası: depoya girmeyen keystore.properties varsa yayın sürümü onunla imzalanır (örnek:
// keystore.properties.example). Yoksa yayın sürümü imzasız çıkar; F-Droid kendi anahtarıyla imzalar.
val keystoreFile: File = rootProject.file("keystore.properties")
val keystore = Properties().apply { if (keystoreFile.exists()) keystoreFile.inputStream().use { load(it) } }

android {
    // Kod paketi com.vakit.app kalır; mağazalardaki kimlik applicationId'dir.
    namespace = "com.vakit.app"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "io.github.devfurkancakir.vakit"
        minSdk = 26
        targetSdk = 36
        versionCode = 3
        versionName = "1.1.1"
    }

    signingConfigs {
        if (keystoreFile.exists()) {
            create("release") {
                storeFile = rootProject.file(keystore.getProperty("storeFile"))
                storePassword = keystore.getProperty("storePassword")
                keyAlias = keystore.getProperty("keyAlias")
                keyPassword = keystore.getProperty("keyPassword")
            }
        }
    }

    // values-* klasörlerinden locales_config.xml üretilir: Android 13+ ayarlarında uygulamaya ayrı dil seçilebilir.
    // Varsayılan values/ klasörünün dili res/resources.properties içinde.
    androidResources {
        generateLocaleConfig = true
    }

    // APK'ya Google'ın şifreli bağımlılık bilgisi eklenmesin (F-Droid bunu kabul etmiyor). Paket (AAB) için açık kalır.
    dependenciesInfo {
        includeInApk = false
    }

    buildTypes {
        release {
            if (keystoreFile.exists()) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
