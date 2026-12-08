plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Signing material is never part of this repository. Release builds read it from
// environment variables and fall back to unsigned output when it is absent
// (CI, a fresh clone).
val keystorePath: String? = System.getenv("KIZSTALL_KEYSTORE_PATH")
val keystorePassword: String? = System.getenv("KIZSTALL_KEYSTORE_PASSWORD")
val signingAlias: String? = System.getenv("KIZSTALL_KEY_ALIAS")
val signingKeyPassword: String? = System.getenv("KIZSTALL_KEY_PASSWORD")
val canSign = listOf(keystorePath, keystorePassword, signingAlias, signingKeyPassword)
    .all { !it.isNullOrBlank() }

android {
    namespace = "com.kizakiworks.kizstall"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.kizakiworks.kizstall"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

    signingConfigs {
        if (canSign) {
            create("release") {
                storeFile = file(keystorePath!!)
                storePassword = keystorePassword
                keyAlias = signingAlias
                keyPassword = signingKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    // Random-access zip reading over a seekable channel (streams entries
    // straight into the install session without extracting to disk).
    implementation("org.apache.commons:commons-compress:1.27.1")

    // Optional silent-install engine; absent Shizuku is handled at runtime.
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")

    testImplementation("junit:junit:4.13.2")
}
