# ---------------------------------------------------------------------------------------------
# WiFi Doctor – R8 configuration (release builds run R8 in full mode: shrink + optimize + obfuscate)
# Most libraries (Compose, Koin, Navigation 3, DataStore, kotlinx.serialization) ship their own
# consumer rules; only app-specific rules belong here. Keep this file minimal: every -keep
# weakens obfuscation and shrinking.
# ---------------------------------------------------------------------------------------------

# Keep line numbers for readable crash stack traces (upload mapping.txt to Play Console),
# but hide the original source file names.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Move every obfuscated class into the root package: smaller dex, harder to reverse engineer.
-repackageclasses ''

# Navigation 3 back stack entries are saved/restored through kotlinx.serialization.
# Keep the generated serializers of our @Serializable route keys.
-keepclassmembers @kotlinx.serialization.Serializable class com.neteinstein.wifidoctor.** {
    *** Companion;
    *** INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class com.neteinstein.wifidoctor.**$$serializer { *; }

# Strip verbose/debug logging from release builds.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Kotlin: drop runtime null-check intrinsics' parameter names (smaller, leaks fewer names).
-assumenosideeffects class kotlin.jvm.internal.Intrinsics {
    public static void checkNotNullParameter(java.lang.Object, java.lang.String);
}
