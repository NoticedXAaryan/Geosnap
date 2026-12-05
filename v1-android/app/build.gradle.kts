import java.util.Properties
import groovy.json.JsonOutput

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Local-only values (never committed): UPI ID for support, release keystore.
val local = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

val previewBuild = providers.gradleProperty("geosnapPreview").map(String::toBoolean).getOrElse(false)

android {
    namespace = "com.geosnap.app"
    // Current Compose/AndroidX releases need API 37.1+ to compile against; targetSdk stays separate.
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = if (previewBuild) "com.geosnap.app.preview" else "com.geosnap.app"
        manifestPlaceholders["geosnapAppLabel"] = "GeoSnap"
        minSdk = 26
        targetSdk = 36
        // v0 (Expo) shipped versionCode 2; v1 starts above it so it installs as an upgrade.
        versionCode = providers.gradleProperty("geosnapVersionCode").map(String::toInt).getOrElse(10)
        versionName = providers.gradleProperty("geosnapVersionName").getOrElse("1.0.0")
        buildConfigField("String", "UPDATE_FEED_URL", JsonOutput.toJson(System.getenv("UPDATE_FEED_URL").orEmpty().ifBlank { local.getProperty("updates.feedUrl", "https://github.com/NoticedXAaryan/Geosnap/releases/latest/download/geosnap-update.json") }))
        // Google Maps SDK key (optional). Without it the app uses its OpenStreetMap view.
        // Restrict the key to this package + signing SHA-1 in Google Cloud Console.
        val mapsKey = System.getenv("GOOGLE_MAPS_ANDROID_API_KEY")?.trim().orEmpty().ifBlank { local.getProperty("maps.apiKey", "").trim() }
        manifestPlaceholders["mapsApiKey"] = mapsKey
        buildConfigField("String", "MAPS_API_KEY", JsonOutput.toJson(mapsKey))
        // Support goes through a hosted payment page (e.g. Razorpay Payment Page), so no UPI ID ships inside the app.
        buildConfigField("String", "SUPPORT_URL", JsonOutput.toJson(System.getenv("GEOSNAP_SUPPORT_URL") ?: local.getProperty("support.url", "")))
    }

    signingConfigs {
        create("release") {
            val store = System.getenv("GEOSNAP_KEYSTORE") ?: local.getProperty("release.storeFile")
            if (store != null && file(store).exists()) {
                storeFile = file(store)
                storePassword = System.getenv("GEOSNAP_STORE_PASSWORD") ?: local.getProperty("release.storePassword")
                keyAlias = System.getenv("GEOSNAP_KEY_ALIAS") ?: local.getProperty("release.keyAlias")
                keyPassword = System.getenv("GEOSNAP_KEY_PASSWORD") ?: local.getProperty("release.keyPassword")
            } else {
                // No release key configured yet: sign with the debug key so the APK still installs.
                initWith(getByName("debug"))
            }
        }
    }

    signingConfigs {
        // Preview builds must keep one certificate so testers upgrade in place. CI passes that keystore
        // (GEOSNAP_PREVIEW_KEYSTORE); locally the machine's debug key is used, as for Preview 1.0 and 1.1.
        create("preview") {
            val store = System.getenv("GEOSNAP_PREVIEW_KEYSTORE")
            if (store != null && file(store).exists()) {
                storeFile = file(store)
                storePassword = System.getenv("GEOSNAP_PREVIEW_STORE_PASSWORD") ?: "android"
                keyAlias = System.getenv("GEOSNAP_PREVIEW_KEY_ALIAS") ?: "androiddebugkey"
                keyPassword = System.getenv("GEOSNAP_PREVIEW_KEY_PASSWORD") ?: "android"
            } else {
                initWith(getByName("debug"))
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (previewBuild) "preview" else "release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.animation)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.navigation.compose)
    implementation(libs.haze)
    implementation(libs.haze.blur)
    implementation(libs.haze.glass)
    implementation(libs.serialization.json)
    implementation(libs.coroutines.android)
    implementation(libs.camerax.core)
    implementation(libs.camerax.camera2)
    implementation(libs.camerax.lifecycle)
    implementation(libs.camerax.video)
    implementation(libs.camerax.view)
    implementation(libs.camerax.extensions)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.transformer)
    implementation(libs.media3.effect)
    implementation(libs.media3.common)
    implementation(libs.play.location)
    implementation(libs.exifinterface)
    implementation(libs.coil.compose)
    implementation(libs.coil.video)
    implementation(libs.osmdroid)
    implementation(libs.maps.compose)
    implementation(libs.play.services.maps)
    implementation(libs.okhttp)

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
}
