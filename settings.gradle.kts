pluginManagement {
    val isCi = System.getenv("CI") == "true"
    repositories {
        if (!isCi) {
            maven("https://maven.aliyun.com/repository/gradle-plugin")
            maven("https://maven.aliyun.com/repository/google")
            maven("https://maven.aliyun.com/repository/public")
        }
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    val isCi = System.getenv("CI") == "true"
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        if (!isCi) {
            mavenLocal()
            maven("https://maven.aliyun.com/repository/public")
            maven("https://maven.aliyun.com/repository/google")
        }
        google()
        mavenCentral()
        maven("https://jitpack.io") {
            content {
                includeGroup("com.github.Adonai")
                includeGroup("com.github.HaoZai000.SoftGlass")
                includeGroup("com.github.HChenX")
            }
        }
    }
}
rootProject.name = "HyacinePlayer"
include(":app")
include(":macrobenchmark")
