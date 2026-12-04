import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/** Module d'écran : bibliothèque Android + Compose + Hilt + dépendances communes des écrans. */
class AndroidFeatureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("pulse.android.library")
            pluginManager.apply("pulse.android.compose")
            pluginManager.apply("pulse.android.hilt")
            dependencies {
                add("implementation", project(":core:model"))
                add("implementation", project(":core:analytics"))
                add("implementation", project(":core:data"))
                add("implementation", project(":core:designsystem"))
                add("implementation", libs.library("androidx-lifecycle-runtime-compose"))
                add("implementation", libs.library("androidx-lifecycle-viewmodel-compose"))
                add("implementation", libs.library("androidx-hilt-navigation-compose"))
                add("implementation", libs.library("androidx-navigation-compose"))
                add("implementation", libs.library("kotlinx-coroutines-android"))
                add("testImplementation", libs.library("kotlinx-coroutines-test"))
            }
        }
    }
}
