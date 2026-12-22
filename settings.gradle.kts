pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}

rootProject.name = "OpenDocScanner"

include(":app")
include(":core:model")
include(":core:designsystem")
include(":core:database")
include(":core:storage")
include(":core:cv")
include(":core:pdf")
include(":core:ocr")
include(":core:office")
include(":core:lan")
include(":feature:library")
include(":feature:camera")
include(":feature:editor")
include(":feature:pdftools")
include(":feature:tools")
include(":feature:settings")
