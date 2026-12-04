plugins {
    alias(libs.plugins.pulse.android.library)
    alias(libs.plugins.pulse.android.hilt)
}

android {
    namespace = "io.github.marshalljr.pulse.core.database"
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.generateKotlin", "true")
}

dependencies {
    api(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.kotlinx.coroutines.android)
}
