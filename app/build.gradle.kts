import java.util.Properties

plugins { id("com.android.application") }
val releaseKeys = Properties()
val releaseKeysFile = rootProject.file("signing/keystore.properties")
if (releaseKeysFile.isFile) releaseKeysFile.inputStream().use { releaseKeys.load(it) }
android {
    namespace = "com.xinye.maoying.tv"
    compileSdk = 36
    defaultConfig { applicationId = "com.xinye.maoying.tv"; minSdk = 21; targetSdk = 36; versionCode = 9; versionName = "0.1.8"; testInstrumentationRunner = "com.xinye.maoying.tv.TransportChecks" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_11; targetCompatibility = JavaVersion.VERSION_11 }
    signingConfigs {
        if (releaseKeysFile.isFile) create("production") {
            storeFile = rootProject.file(releaseKeys.getProperty("storeFile"))
            storePassword = releaseKeys.getProperty("storePassword")
            keyAlias = releaseKeys.getProperty("keyAlias")
            keyPassword = releaseKeys.getProperty("keyPassword")
            enableV1Signing = true
            enableV2Signing = true
        }
    }
    buildTypes { release {
        isMinifyEnabled = false
        if (releaseKeysFile.isFile) signingConfig = signingConfigs.getByName("production")
    } }
}
dependencies {
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
}
