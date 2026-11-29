import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// 默认服务器地址只从本地的 local.properties 读取（不纳入版本库），开源代码里不写死任何服务器：
//   meow.defaultServer=https://your-meow-api.example.com
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
// 也可用 -Pmeow.defaultServer=... 覆盖（发布公开版时传空值，保证不内置任何服务器）
val defaultServer = (providers.gradleProperty("meow.defaultServer").orNull
    ?: localProps.getProperty("meow.defaultServer", "")).trim().trimEnd('/')

android {
    namespace = "top.geeks3.meow"
    compileSdk = 37
    buildToolsVersion = "37.0.0"

    // 发布签名从 local.properties 读取（不纳入版本库）：
    //   meow.signing.storeFile / storePassword / keyAlias / keyPassword
    // 没有配置时 release 包回退为调试签名，方便自行编译自用
    val releaseSigning = localProps.getProperty("meow.signing.storeFile")?.let { path ->
        signingConfigs.create("release") {
            storeFile = file(path)
            storePassword = localProps.getProperty("meow.signing.storePassword")
            keyAlias = localProps.getProperty("meow.signing.keyAlias")
            keyPassword = localProps.getProperty("meow.signing.keyPassword")
        }
    }

    defaultConfig {
        applicationId = "top.geeks3.meow"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "1.1.0"
        buildConfigField("String", "DEFAULT_API_BASE", "\"$defaultServer\"")
    }

    buildTypes {
        release {
            // R8 压缩与优化：Compose 在未优化的 debug 包里明显更慢，测流畅度请用 release 包
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = releaseSigning ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        optIn.add("androidx.compose.material3.ExperimentalMaterial3Api")
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3:1.5.0-alpha29")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("com.squareup.okhttp3:okhttp:5.5.0")
    // 液态玻璃效果：https://github.com/Kyant0/AndroidLiquidGlass
    implementation("io.github.kyant0:backdrop:2.0.1")
    implementation("io.github.kyant0:shapes:1.2.1")
    // 消息图标（Bark 的 icon 参数）
    implementation("io.coil-kt.coil3:coil-compose:3.6.3")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.6.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    testImplementation("junit:junit:4.13.2")
}
