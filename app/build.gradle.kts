// Doimiy imzo kaliti (CI'da APP_SIGNING secret'idan olinadi). Kalit bir xil bo'lgani uchun
// yangi versiya eskisining ustidan o'rnatiladi — oldingisini o'chirish shart emas.
val keystorePath: String? = System.getenv("HIMOYACHI_KEYSTORE")
val keystorePassword: String? = System.getenv("HIMOYACHI_KEYSTORE_PASSWORD")
// Har bir CI yig'ishida oshib boradi: Android faqat kattaroq versiyani "yangilanish" deb qabul qiladi.
val buildNumber: Int? = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("io.github.takahirom.roborazzi")
}

android {
    namespace = "uz.himoyachi"
    compileSdk = 35

    defaultConfig {
        applicationId = "uz.himoyachi"
        minSdk = 26
        targetSdk = 35
        versionCode = 100 + (buildNumber ?: 0)
        versionName = "0.3." + (buildNumber?.toString() ?: "dev")

        // Tahdidlar bazasi manzili (oxirida "/" bo'lsin) va uni imzolagan kalitning OCHIQ qismi.
        // Maxfiy kalit faqat GitHub Secrets'da (FEED_SIGNING_KEY) saqlanadi.
        buildConfigField("String", "FEED_URL", "\"https://raw.githubusercontent.com/UtkirVapayev/Himoyachi/feed/\"")
        buildConfigField("String", "FEED_PUBLIC_KEY", "\"MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEIXS3bE9GtPxdgLfNLEhYyrecnnsIhzuGMHU8tum24yct/DM29e3wBJYIzaghll8BxKGWedBZSFCvdHSqPxv9Kg==\"")
    }

    signingConfigs {
        if (keystorePath != null && keystorePassword != null) {
            create("himoyachi") {
                storeFile = file(keystorePath)
                storePassword = keystorePassword
                keyAlias = "himoyachi"
                keyPassword = keystorePassword
                storeType = "pkcs12"
            }
        }
    }

    buildTypes {
        debug {
            signingConfigs.findByName("himoyachi")?.let { signingConfig = it }
        }
        release {
            signingConfigs.findByName("himoyachi")?.let { signingConfig = it }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    testOptions {
        unitTests {
            // Robolectric ekran suratlari uchun resurslar kerak
            isIncludeAndroidResources = true
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(project(":core"))

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    // Ekran suratlari testlari (emulyatorsiz, JVM'da)
    testImplementation(platform("androidx.compose:compose-bom:2024.12.01"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.32.2")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.32.2")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-junit-rule:1.32.2")
    implementation("androidx.compose.ui:ui-tooling-preview")
}
