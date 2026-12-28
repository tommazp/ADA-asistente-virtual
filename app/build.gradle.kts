import java.util.Properties

plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }

val firma = Properties().apply { rootProject.file("firma.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) } }

android {
    namespace = "app.ada.movil"
    compileSdk = 36
    defaultConfig {
        applicationId = "app.ada.movil"
        minSdk = 26
        targetSdk = 35
        versionCode = 37
        versionName = "3.9"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }
    signingConfigs {
        if (firma.isNotEmpty()) create("ada") {
            storeFile = rootProject.file("ada.jks"); storePassword = firma.getProperty("clave"); keyAlias = "ada"; keyPassword = firma.getProperty("clave")
        }
    }
    // El emulador de PC necesita x86_64; el APK para el teléfono no lo lleva.
    // La versión completa puede manejar otras apps: gradle assembleRelease -Pmanos
    // Ve qué suena en cualquier app, sin manejarlas: gradle assembleRelease -Pmusica
    if (project.hasProperty("musica")) sourceSets.getByName("release").manifest.srcFile("src/musica/AndroidManifest.xml")
    if (project.hasProperty("manos")) sourceSets.getByName("release").manifest.srcFile("src/manos/AndroidManifest.xml")
    buildTypes { debug { ndk { abiFilters += "x86_64" } }; release { signingConfig = signingConfigs.findByName("ada") ?: signingConfigs.getByName("debug"); isMinifyEnabled = false } }
    // El SQL de la base viaja en la app para copiarlo desde el teléfono.
    sourceSets.getByName("main").assets.srcDir(rootProject.file("supabase"))
    androidResources { noCompress += "onnx" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(files("libs/sherpa-onnx.aar"))
}
