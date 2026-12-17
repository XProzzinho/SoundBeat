plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.geanalves.soundbeat"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.geanalves.soundbeat"
        minSdk = 24
        targetSdk = 34
        // o GitHub Actions passa o número do build: cada build novo é uma versão maior
        val build = (project.findProperty("versionCode") as String?)?.toIntOrNull() ?: 1
        versionCode = build
        versionName = "1.$build"

        // login + chave de uso: o GitHub Actions passa as configurações do Firebase (Secrets do repositório).
        // Sem elas o login fica desligado e o app abre direto, como antes.
        fun cfg(nome: String) = ((project.findProperty(nome) as String?) ?: System.getenv(nome) ?: "").trim()
        buildConfigField("String", "FIREBASE_API_KEY", "\"${cfg("FIREBASE_API_KEY")}\"")
        buildConfigField("String", "FIREBASE_PROJECT_ID", "\"${cfg("FIREBASE_PROJECT_ID")}\"")
    }

    buildFeatures { buildConfig = true }

    // a chave fica fora do repositório: o GitHub Actions monta a partir do segredo SB_CHAVE (.github/scripts/chave.py)
    val chave = System.getenv("SB_KEYSTORE")?.takeIf { it.isNotBlank() }
    signingConfigs {
        if (chave != null) create("soundbeat") {
            storeFile = file(chave)
            storeType = "pkcs12"
            storePassword = System.getenv("SB_KEYSTORE_PASS")
            keyAlias = "soundbeat"
            keyPassword = System.getenv("SB_KEYSTORE_PASS")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (chave != null) signingConfig = signingConfigs.getByName("soundbeat")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

dependencies {
    implementation("androidx.webkit:webkit:1.11.0")
}
