pluginManagement {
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

rootProject.name = "dj"

include(
    ":app",
    ":domain",
    ":core:model",
    ":core:common",
    ":core:database",
    ":core:media",
    ":core:designsystem",
    ":audio:api",
    ":audio:engine",
    ":prep:api",
    ":prep:analysis",
    ":prep:stems-external",
    ":platform:playback",
    ":platform:preparation",
    ":feature:mixer",
    ":feature:library",
    ":feature:prep",
    ":feature:settings",
)
