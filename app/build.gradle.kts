plugins { id("com.android.application") }
android {
    namespace = "com.xinye.maoying.tv"
    compileSdk = 36
    defaultConfig { applicationId = "com.xinye.maoying.tv"; minSdk = 21; targetSdk = 36; versionCode = 9; versionName = "0.1.8"; testInstrumentationRunner = "com.xinye.maoying.tv.TransportChecks" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_11; targetCompatibility = JavaVersion.VERSION_11 }
    buildTypes { release { isMinifyEnabled = false } }
}
dependencies {
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
}
