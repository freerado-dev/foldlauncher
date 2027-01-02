plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "sk.orbit.launcher"
    compileSdk = 35

    defaultConfig {
        // Iné ID ako Fold Launcher – obidva launchery môžu byť nainštalované naraz.
        applicationId = "sk.orbit.launcher"
        minSdk = 29
        targetSdk = 35
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = "1.0." + (System.getenv("GITHUB_RUN_NUMBER") ?: "0")
    }

    // Podpisový kľúč je v repozitári zašifrovaný; heslo je len v tajnom nastavení GitHubu (ORBIT_SIGN_PASSWORD).
    val signPass: String? = System.getenv("ORBIT_SIGN_PASSWORD")?.takeIf { it.isNotBlank() }
    signingConfigs {
        create("release") {
            storeFile = file("orbit-release.p12")
            storeType = "PKCS12"
            storePassword = signPass
            keyAlias = "orbit"
            keyPassword = signPass
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }
    lint { checkReleaseBuilds = false }
    // bez hesla sa release nezostaví (nikdy nepodpíšeme iným kľúčom)
    gradle.taskGraph.whenReady {
        if (allTasks.any { it.name.contains("Release") } && signPass == null)
            throw GradleException("Chýba tajné heslo ORBIT_SIGN_PASSWORD (GitHub → Settings → Secrets and variables → Actions)")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
}
