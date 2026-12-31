# Keep Shizuku UserService binder class and Shizuku API/Provider classes
-keep class com.ihernux.a55opti.collector.ReadOnlyShellService { *; }
-keep interface com.ihernux.a55opti.collector.IReadOnlyShellService { *; }
-keep class rikka.shizuku.** { *; }
-keep interface rikka.shizuku.** { *; }
-keep class moe.shizuku.** { *; }
-dontwarn rikka.shizuku.**
-dontwarn moe.shizuku.**
