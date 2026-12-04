pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Pulse"

include(":app")
include(":core:model")
include(":core:analytics")
include(":core:designsystem")
include(":core:database")
include(":core:datastore")
include(":core:data")
include(":data:garmin")
include(":sync")
include(":feature:today")
include(":feature:detail")
include(":feature:signals")
include(":feature:journal")
include(":feature:trends")
include(":feature:settings")
