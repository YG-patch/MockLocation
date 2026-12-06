# MockLocation — R8 / ProGuard 规则
#
# 当前 app/build.gradle.kts 里 release 的 isMinifyEnabled = false，
# 这个文件不会被读取。一旦你打开混淆（isMinifyEnabled = true），下面生效。

# 保留行号，崩溃栈才有意义
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# osmdroid 通过反射拿资源和类，混淆后容易在运行期崩
-keep class org.osmdroid.** { *; }
-dontwarn org.osmdroid.**

# 本 App 与系统 LocationManager 交互的 provider 名是字符串常量，
# 不需要额外 keep；但 Service 被 manifest 引用，不能让 R8 改名删掉
-keep class io.github.ygpatch.mocklocation.mock.MockLocationService { *; }
