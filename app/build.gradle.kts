import java.util.Properties

plugins {
    id("com.android.application") version "9.5.3"
}

// The Google Play signing key lives outside the project, so it is never shared along with the code.
val keyFolder = rootProject.file("../guitar-tuner-key")

android {
    namespace = "com.freetuner.guitar"
    compileSdk = 36

    defaultConfig {
        // The app's permanent ID on Google Play. Change it now or never: it cannot change after the first upload.
        applicationId = "com.teracomet.guitartuner"
        minSdk = 23 // Android 6, so old and cheap phones work
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    signingConfigs {
        if (keyFolder.exists()) create("upload") {
            val password = Properties().apply { keyFolder.resolve("key.properties").inputStream().use(::load) }.getProperty("password")
            storeFile = keyFolder.resolve("upload.jks")
            storePassword = password
            keyAlias = "upload"
            keyPassword = password
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("upload")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    // For tests only. The app itself uses nothing but Android.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
}

// The app file to share, under a readable name: apk/FreeGuitarTuner.apk
val namedApk = tasks.register<Copy>("namedApk") {
    from(layout.buildDirectory.file("outputs/apk/debug/app-debug.apk"))
    into(rootProject.layout.projectDirectory.dir("apk"))
    rename { "AJsGuitarTuner.apk" }
}
tasks.matching { it.name == "assembleDebug" }.configureEach { finalizedBy(namedApk) }

// The file to upload to Google Play: apk/FreeGuitarTuner.aab
val namedBundle = tasks.register<Copy>("namedBundle") {
    from(layout.buildDirectory.file("outputs/bundle/release/app-release.aab"))
    into(rootProject.layout.projectDirectory.dir("apk"))
    rename { "AJsGuitarTuner.aab" }
}
tasks.matching { it.name == "bundleRelease" }.configureEach { finalizedBy(namedBundle) }
