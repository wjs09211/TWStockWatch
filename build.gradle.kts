import org.jetbrains.intellij.platform.gradle.tasks.RunIdeTask
import org.jetbrains.kotlin.gradle.dsl.JvmDefaultMode

plugins {
    id("org.jetbrains.kotlin.jvm") version "2.3.0"
    id("org.jetbrains.intellij.platform") version "2.20.1"
}

group = "com.twstock"
version = "0.1.1"

repositories {
    mavenCentral()
    intellijPlatform { defaultRepositories() }
}

dependencies {
    intellijPlatform {
        // 用最低支援版本編譯，避免用到舊版 IDE 沒有的 API
        // 若已裝有 2024.3 的 JetBrains IDE，可用 -PlocalIdePath=/path/to/IDE.app 省下大型下載
        val localIdePath = providers.gradleProperty("localIdePath").orNull
        if (localIdePath != null) local(localIdePath) else intellijIdeaCommunity("2024.3")
    }
    testImplementation("junit:junit:4.13.2")
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        // 不產生介面預設方法的橋接，否則會被判定為使用平台內部 API
        jvmDefault = JvmDefaultMode.NO_COMPATIBILITY
    }
}

intellijPlatform {
    buildSearchableOptions = false

    pluginConfiguration {
        ideaVersion {
            sinceBuild = "243"
            // 不設上限，新版 IDE 也能安裝
            untilBuild = provider { null }
        }
    }

    signing {
        certificateChain = providers.environmentVariable("CERTIFICATE_CHAIN")
        privateKey = providers.environmentVariable("PRIVATE_KEY")
        password = providers.environmentVariable("PRIVATE_KEY_PASSWORD")
    }

    publishing {
        token = providers.gradleProperty("intellijPlatformPublishingToken")
    }
}

// 用本機的 PyCharm 開測試 IDE（免授權）：./gradlew runPyCharm
intellijPlatformTesting.runIde.register("runPyCharm") {
    localPath = file(providers.gradleProperty("pyCharmPath").getOrElse("/Applications/PyCharm.app"))
}

tasks.withType<RunIdeTask>().configureEach {
    // 開專案後直接顯示台股視窗，方便測試
    systemProperty("twstock.autoOpen", "true")
    // 模擬盤中用，由 dev/simulate_market.py 帶入
    providers.gradleProperty("twstockApiUrl").orNull?.let { systemProperty("twstock.apiUrl", it) }
    providers.gradleProperty("twstockNow").orNull?.let { systemProperty("twstock.now", it) }
}
