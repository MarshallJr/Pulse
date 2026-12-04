plugins {
    alias(libs.plugins.pulse.android.library)
    alias(libs.plugins.pulse.android.hilt)
}

android {
    namespace = "io.github.marshalljr.pulse.core.datastore"
}

dependencies {
    api(project(":core:model"))
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.tink.android)
    implementation(libs.kotlinx.coroutines.android)
}
