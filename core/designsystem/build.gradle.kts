plugins {
    alias(libs.plugins.pulse.android.library)
    alias(libs.plugins.pulse.android.compose)
}

android {
    namespace = "io.github.marshalljr.pulse.core.designsystem"
}

dependencies {
    api(project(":core:analytics"))
    implementation(libs.androidx.core.ktx)
}
