import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

/**
 * 签名材料从 `keystore.properties` 读（该文件不进仓库）。
 *
 * 没有这个文件也能构建，release 包会退回 debug 签名 —— 能用，但和正式签名不是一套，
 * 换签名覆盖安装会失败，需要先卸载。
 */
val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

android {
    namespace = "io.github.wuqiao309.clearapp"
    compileSdk = 35

    defaultConfig {
        // LSPosed 官方模块仓库要求包名是「自己拥有的域名」或 `io.github.<用户名>`，否则不予收录。
        applicationId = "io.github.wuqiao309.clearapp"
        minSdk = 24
        targetSdk = 35
        versionCode = 7
        versionName = "1.2.0"
    }

    signingConfigs {
        if (keystoreProperties.getProperty("storeFile") != null) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    // 用来在启动日志里打出模块版本 —— 「装完模块第一次冷启可能仍跑旧版本」这个坑反复遇到，
    // 日志里能直接看到跑的是哪一版，比对着 APK 时间戳猜强。
    buildFeatures {
        buildConfig = true
    }

    // Xposed 模块的入口与元数据按 libxposed 约定从 resources 打包进 META-INF/xposed/。
    packaging {
        resources {
            excludes += "META-INF/*.version"
        }
    }
}

dependencies {
    // 模块 API 由宿主框架提供，绝不能打进 APK。
    // 除此之外**没有任何运行时依赖** —— 早先用过 DexKit 做「按结构查 dex」的兜底，
    // 但它是唯一的原生库（4 个 ABI 共 1.44 MB，占整包六成），而它只服务一条从未触发过的规则，
    // 已整体移除。现在定位目标全靠可读名 + 按形参表找，见 docs/升级维护.md。
    compileOnly(libs.libxposed.api)
}
