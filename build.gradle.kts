// Root build file: only declares plugins, no build logic here.
// AGP 9.0+ 内置 Kotlin（KGP 2.2.10），无需声明 org.jetbrains.kotlin.android；
// Compose 编译器插件版本需与内置 KGP 版本保持一致。
plugins {
    id("com.android.application") version "9.4.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.10" apply false
}
