import java.util.Properties

plugins { id("com.android.application") }

// The real JSON file is supplied by the owner of the Firebase project.
// With no JSON, the project still builds so its UI can be inspected.
// Authentication stays disabled until a real google-services.json is added.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

val localMapProperties = Properties().apply {
    val local = rootProject.file("local.properties")
    if (local.isFile) local.inputStream().use { load(it) }
}
val mapsApiKey = (providers.gradleProperty("MAPS_API_KEY").orNull
    ?: localMapProperties.getProperty("MAPS_API_KEY", "")).trim()
val mapsConfigured = mapsApiKey.startsWith("AIza") && mapsApiKey.length > 30
android {
    namespace = "pk.edu.nfciet.shopease"
    compileSdk = 36
    defaultConfig {
        applicationId = "pk.edu.nfciet.shopease"
        minSdk = 26
        targetSdk = 34
        versionCode = 7
        versionName = "4.2.1"
        manifestPlaceholders["MAPS_API_KEY"] = if (mapsConfigured) mapsApiKey else "NOT_CONFIGURED"
        buildConfigField("boolean", "MAPS_CONFIGURED", mapsConfigured.toString())
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { viewBinding = false; buildConfig = true; resValues = true }
}

dependencies {
    implementation("org.osmdroid:osmdroid-android:6.1.20")
    implementation("com.google.android.gms:play-services-maps:20.1.0")
    implementation("com.google.android.gms:play-services-location:21.4.0")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.fragment:fragment:1.8.9")
    implementation("com.google.android.material:material:1.13.0")
    implementation(platform("com.google.firebase:firebase-bom:35.1.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.github.bumptech.glide:glide:4.16.0")
    implementation("androidx.recyclerview:recyclerview:1.4.0")
}
