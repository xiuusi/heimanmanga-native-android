-keepattributes Signature
-keep class io.xiuusi.heimanmanga.data.model.** { *; }
-dontwarn org.slf4j.**
# MediaPipe Tasks 通过 JNI 按类名/方法名注册与回调，release 混淆必须保留。
-keep class com.google.mediapipe.** { *; }
-keep class com.google.protobuf.** { *; }
-keep class com.google.flogger.** { *; }
# MediaPipe 的 Graph 静态初始化会用 Flogger 做调用者栈查找；实际依赖包是
# com.google.common.flogger（Guava Flogger），R8 重命名/内联其调用栈帧会抛
# "no caller found on the stack"，必须保留。
-keep class com.google.common.flogger.** { *; }
-dontwarn com.google.mediapipe.**
