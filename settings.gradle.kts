pluginManagement {
    repositories {
        maven("https://maven.aliyun.com/repository/gradle-plugin")
        maven("https://maven.aliyun.com/repository/google")
        maven("https://maven.aliyun.com/repository/public")
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenLocal()
        maven("https://maven.aliyun.com/repository/public")
        maven("https://maven.aliyun.com/repository/google")
        mavenCentral()
        maven("https://jitpack.io") {
            content {
                includeGroup("com.github.Adonai")
                includeGroup("com.github.HaoZai000.SoftGlass")
                includeGroup("com.github.HChenX")
            }
        }
        google()
    }
}
rootProject.name = "HyacinePlayer"
include(":app")
include(":macrobenchmark")
