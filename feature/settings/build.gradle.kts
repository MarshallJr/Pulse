plugins {
    alias(libs.plugins.pulse.android.feature)
}

android {
    namespace = "io.github.marshalljr.pulse.feature.settings"
}

dependencies {
    implementation(libs.androidx.activity.compose)
}
