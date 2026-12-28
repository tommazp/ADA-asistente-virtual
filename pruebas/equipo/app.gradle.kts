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
        versionCode = 3
        versionName = "1.2"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }
    signingConfigs {
        if (firma.isNotEmpty()) create("ada") {
            storeFile = rootProject.file("ada.jks"); storePassword = firma.getProperty("clave"); keyAlias = "ada"; keyPassword = firma.getProperty("clave")
        }
    }
    // El emulador de PC necesita x86_64; el APK para el teléfono no lo lleva.
    buildTypes { debug { ndk { abiFilters += "x86_64" } }; release { signingConfig = signingConfigs.findByName("ada") ?: signingConfigs.getByName("debug"); isMinifyEnabled = false } }
    testOptions { unitTests { isIncludeAndroidResources = true; all { it.setForkEvery(1); it.maxHeapSize = "2g"; it.systemProperty("robolectric.dependency.repo.url","https://maven-central.storage-download.googleapis.com/maven2"); it.systemProperty("robolectric.dependency.repo.id","gcs"); it.systemProperty("robolectric.graphicsMode","NATIVE") } } }
    androidResources { noCompress += "onnx" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(files("libs/sherpa-onnx.aar"))
    testImplementation("junit:junit:4.13.2"); testImplementation("org.robolectric:robolectric:4.14.1")
}
