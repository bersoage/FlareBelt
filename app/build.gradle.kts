import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

// Número de beta: lo pone GitHub Actions al compilar. Compilado a mano queda en 0 ("dev").
val beta = System.getenv("BETA")?.toIntOrNull() ?: 0

// Secretos fuera del repo: clave de TMDb en local.properties (o variable de entorno en el CI).
val local = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val tmdbKey = System.getenv("TMDB_API_KEY") ?: local.getProperty("tmdb.apiKey") ?: ""
// Simkl (AUTH V2, sin client_secret): el client_id es público según Simkl, pero igual entra al compilar.
// FlareBelt en Simkl (AUTH V2, "TV, devices & command line"): sin client_secret; Simkl dice que el client_id se puede publicar.
// Beta 68: clave de la app en OpenSubtitles (una por app; cada usuario entra con su cuenta). Secreto de GitHub, nunca en el repo.
val osKey = System.getenv("OPENSUBTITLES_API_KEY")?.ifBlank { null } ?: local.getProperty("opensubtitles.apiKey") ?: ""
val simklId = System.getenv("SIMKL_CLIENT_ID")?.ifBlank { null } ?: local.getProperty("simkl.clientId")
    ?: "8ff95c8de7250721867525f7703e5237c45c04d9cdeac0dd896f1a21033daba7"

// Firma: el keystore NUNCA va al repo. En el CI se arma con los secretos del repositorio.
val keystoreFile = System.getenv("KEYSTORE_FILE")

android {
    namespace = "app.flarebelt"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.flarebelt"
        minSdk = 30
        targetSdk = 35
        versionCode = if (beta > 0) beta else 1
        versionName = if (beta > 0) "beta $beta" else "dev"
        buildConfigField("int", "BETA", "$beta")
        buildConfigField("String", "TMDB_API_KEY", "\"$tmdbKey\"")
        buildConfigField("String", "SIMKL_CLIENT_ID", "\"$simklId\"")
        buildConfigField("String", "OPENSUBTITLES_API_KEY", "\"$osKey\"")
    }

    signingConfigs {
        if (keystoreFile != null) {
            create("release") {
                storeFile = file(keystoreFile)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            // Achica el APK (sobre todo el paquete de íconos): de ~42 MB a pocos MB.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Sin los secretos (compilación local o de prueba) se firma con la clave de depuración y NO se publica.
            signingConfig = if (keystoreFile != null) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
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
    packaging {
        resources {
            // Choques de archivos de BouncyCastle (lo usa smbj para entrar a Windows)
            excludes += listOf("META-INF/versions/9/OSGI-INF/MANIFEST.MF", "META-INF/DEPENDENCIES", "META-INF/INDEX.LIST")
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.03")
    implementation(composeBom)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // Índice (docs/ARQUITECTURA.md: Room)
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // Indexación con la app cerrada: cada unas horas y al enchufar un USB
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    // Beta 133: filas en la pantalla de inicio de Android TV.
    implementation("androidx.tvprovider:tvprovider:1.1.0")

    // Carátulas de TMDb con caché (docs/ARQUITECTURA.md: Coil)
    implementation("io.coil-kt:coil-compose:2.7.0")

    // Carpetas compartidas de Windows (SMB2/3)
    implementation("com.hierynomus:smbj:0.13.0")
    implementation("org.bouncycastle:bcprov-jdk18on:1.78.1")
    // Listar las carpetas compartidas de la PC (como el Explorador de Windows)
    implementation("com.rapid7.client:dcerpc:0.12.1") {
        exclude(group = "org.bouncycastle", module = "bcprov-jdk15on")
    }
}
