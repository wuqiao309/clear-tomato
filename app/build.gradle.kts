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
        versionCode = 5
        versionName = "1.1.1"

        /**
         * 只打 arm64-v8a。
         *
         * 模块里唯一的原生库是 DexKit 的 `libdexkit.so`（结构兜底用），依赖打进来是 4 个 ABI 各一份、
         * 且 .so 在 APK 里不压缩 —— 四份加起来 1.44 MB，占了整个包的 61%，而设备每次只会加载其中
         * 一份。现在的手机（含本项目的实测机 K70 至尊版）都是 arm64-v8a，其余三份纯属占位。
         *
         * 代价：32 位 / x86 设备上 DexKit 加载不了，**按名字的规则照常工作**，只是失去按结构找回的
         * 兜底能力（StructuralFinder 已经做了降级，不会崩）。
         */
        ndk {
            abiFilters += "arm64-v8a"
        }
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
    compileOnly(libs.libxposed.api)

    // 按结构找类/方法的兜底（混淆名升级后会变，结构不会）。只在按名字找不到时才用到。
    implementation(libs.dexkit)
}
