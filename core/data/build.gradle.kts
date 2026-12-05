plugins {
    alias(libs.plugins.pulse.android.library)
    alias(libs.plugins.pulse.android.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "io.github.marshalljr.pulse.core.data"
}

dependencies {
    api(project(":core:model"))
    api(project(":core:analytics"))
    api(project(":core:datastore"))
    implementation(project(":core:database"))
    implementation(project(":data:garmin"))
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.androidx.core.ktx)

    testImplementation(libs.kotlinx.coroutines.test)
}
