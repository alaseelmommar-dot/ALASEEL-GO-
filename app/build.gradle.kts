plugins { id("com.android.application") }

android {
    namespace = "com.alaseelgo.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.alaseelgo.app"
        minSdk = 23
        targetSdk = 35
        versionCode = 2
        versionName = "1.0"
    }
}

dependencies {
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.9.0")
    implementation("com.google.mlkit:image-labeling:17.0.9")
}
