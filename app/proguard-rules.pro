-dontwarn org.bouncycastle.**
-dontwarn javax.naming.**
-dontwarn javax.mail.**
-dontwarn javax.activation.**

# JNI 入口：原生层按名字反查 Java 方法，混淆即失效。
-keepclasseswithmembernames class * {
    native <methods>;
}

# 宿主与内嵌模块自有代码（含 JS 桥、反射装配、内嵌短剧入口），整体保留。
-keep class com.hongguotv.nativeapp.** { *; }
-keep class com.hongguotv.core.** { *; }
-keep class com.hongguotv.iduanju.** { *; }

# 果幕 Flutter 嵌入层。
-keep class io.flutter.** { *; }
-dontwarn io.flutter.**
