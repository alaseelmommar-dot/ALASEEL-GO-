plugins { id("com.android.application") }

android {
    namespace = "com.alaseelgo.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.alaseelgo.app"
        minSdk = 23
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }
}

dependencies {
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.9.0")
}
