import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.pulse.android.compose)
    alias(libs.plugins.pulse.android.hilt)
}

/**
 * Clé de signature stable des releases, fournie par la CI (secrets GitHub) :
 * une même clé pour toutes les versions, sinon Android refuse la mise à jour par-dessus l'appli installée.
 */
val releaseKeystore: File? = System.getenv("PULSE_KEYSTORE_PATH")?.let(::file)?.takeIf { it.exists() }

android {
    namespace = "io.github.marshalljr.pulse"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.marshalljr.pulse"
        minSdk = 26
        targetSdk = 36
        versionCode = 5
        versionName = "0.5.0"
        manifestPlaceholders["appLabel"] = "Pulse"
    }

    signingConfigs {
        create("release") {
            if (releaseKeystore != null) {
                storeFile = releaseKeystore
                storePassword = System.getenv("PULSE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("PULSE_KEY_ALIAS")
                keyPassword = System.getenv("PULSE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Hors CI (pas de clé fournie), on signe avec la clé de debug locale pour pouvoir tester ;
            // le workflow de release refuse de publier sans la clé stable.
            signingConfig = if (releaseKeystore != null) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
        debug {
            // Les APK de test (PR) s'installent à côté de l'appli, sans jamais toucher à ses données.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            manifestPlaceholders["appLabel"] = "Pulse (test)"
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

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:data"))
    implementation(project(":core:designsystem"))
    implementation(project(":sync"))
    implementation(project(":feature:today"))
    implementation(project(":feature:detail"))
    implementation(project(":feature:signals"))
    implementation(project(":feature:journal"))
    implementation(project(":feature:trends"))
    implementation(project(":feature:settings"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
}
