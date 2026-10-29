plugins {
    id("com.android.application") version "9.4.1" apply false
    // 固定 Kotlin 版本；AGP 9 自带 Kotlin 支持，模块里只需应用 Compose 编译器插件
    id("org.jetbrains.kotlin.android") version "2.4.20" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.20" apply false
}
