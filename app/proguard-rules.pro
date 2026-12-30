# 保留 JNI 回调入口：本地库通过完整类名和方法名查找
-keep class com.hamdmr.app.audio.AmbeCodec { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}

# osmdroid 通过反射/资源加载部分组件，保留其实现避免地图异常
-keep class org.osmdroid.** { *; }
-keep class org.osmdroid.tileprovider.modules.** { *; }
-dontwarn org.osmdroid.**

# AndroidX / Compose 自带的 consumer rules 会保留必要类
