pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // 果幕 Flutter module AAR（flutter build aar 产物，本地构建生成，不入库）。
        maven { url = uri("${rootDir}/feature-guomu/build/host/outputs/repo") }
        maven { url = uri("https://storage.googleapis.com/download.flutter.io") }
    }
}
rootProject.name = "HongguoTVNative"
include(":core", ":app", ":decoder-ffmpeg", ":feature-iduanju")
