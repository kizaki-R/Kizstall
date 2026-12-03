# Shizuku's newProcess() is reached by reflection (it is @RestrictTo rather
# than public API), so R8 must not rename or strip it.
-keep class rikka.shizuku.Shizuku { *; }
-keep class rikka.shizuku.** { *; }
-dontwarn rikka.shizuku.**

# Started by name with app_process, so nothing in the app references it for R8 to see.
-keep class com.kizakiworks.kizstall.root.DefaultInstallerTool {
    public static void main(java.lang.String[]);
}
