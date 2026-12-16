import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// Credenciais de assinatura release (arquivo fora do git). Se ausente, o release
// cai no debug signing (permite buildar sem os segredos, ex.: em CI/outra máquina).
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) keystorePropsFile.inputStream().use { load(it) }
}

// Configuração local (fora do git): servidor pré-preenchido no login.
// Ex. em local.properties:  xandeflix.defaultServer=https://jellyfin.exemplo.com
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.processoagil.jellystream"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.processoagil.jellystream"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Identificação do cliente enviada ao Jellyfin no header Authorization.
        buildConfigField("String", "CLIENT_NAME", "\"Xandeflix\"")
        buildConfigField("String", "CLIENT_VERSION", "\"$versionName\"")
        buildConfigField(
            "String", "DEFAULT_SERVER",
            "\"${localProps.getProperty("xandeflix.defaultServer", "")}\"",
        )
    }

    signingConfigs {
        if (keystorePropsFile.exists()) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // Usa a assinatura release se houver keystore.properties; senão, debug.
            signingConfig = if (keystorePropsFile.exists()) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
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
        compose = true
        buildConfig = true
    }
}

dependencies {
    // Core / lifecycle
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    // Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.bundles.compose)
    implementation(libs.androidx.navigation.compose)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    // Rede (Retrofit + OkHttp + kotlinx.serialization)
    implementation(libs.bundles.network)

    // Player + Cast
    implementation(libs.bundles.media3)
    implementation(libs.play.services.cast.framework)
    // AppCompat: necessário para o tema do MediaRouteButton / diálogo do Cast
    implementation(libs.androidx.appcompat)

    // Imagens
    implementation(libs.coil.compose)

    // Persistência (sessão / preferências)
    implementation(libs.androidx.datastore.preferences)
}
