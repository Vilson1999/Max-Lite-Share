# Strip all android.util.Log calls and short-circuit Log.isLoggable(...) to false so
# guarded debug logging blocks and their string allocations are dead-code eliminated.
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int) return false;
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static int wtf(...);
    public static int println(int, java.lang.String, java.lang.String);
    public static java.lang.String getStackTraceString(java.lang.Throwable) return "";
}

# Ensure Compose runtime tracing & debug inspector flags are dead-code eliminated across all AARs.
-assumenosideeffects class androidx.compose.runtime.ComposerKt {
    public static boolean isTraceInProgress() return false;
    public static void traceEventStart(int, int, int, java.lang.String);
    public static void traceEventStart(int, java.lang.String);
    public static void traceEventEnd();
}

-assumenosideeffects class androidx.compose.ui.platform.InspectableValueKt {
    public static boolean isDebugInspectorInfoEnabled() return false;
}

-assumenosideeffects class kotlinx.coroutines.DebugKt {
    public static boolean getASSERTIONS_ENABLED() return false;
    public static boolean getDEBUG() return false;
    public static boolean getRECOVER_STACK_TRACES() return false;
}

# Strip Compose/AndroidX tracing overhead and tracing string allocations in minified APKs.
-assumenosideeffects class android.os.Trace {
    public static boolean isEnabled() return false;
    public static void beginSection(java.lang.String);
    public static void endSection();
    public static void beginAsyncSection(java.lang.String, int);
    public static void endAsyncSection(java.lang.String, int);
}

-assumenosideeffects class androidx.core.os.TraceCompat {
    public static boolean isEnabled() return false;
    public static void beginSection(java.lang.String);
    public static void endSection();
}

-assumenosideeffects class androidx.tracing.Trace {
    public static boolean isEnabled() return false;
    public static void beginSection(java.lang.String);
    public static void endSection();
    public static void beginAsyncSection(java.lang.String, int);
    public static void endAsyncSection(java.lang.String, int);
}

# Strip Kotlin null-check assertion calls and their parameter-name string allocations from AARs.
-assumenosideeffects class kotlin.jvm.internal.Intrinsics {
    public static void checkNotNull(java.lang.Object);
    public static void checkNotNull(java.lang.Object, java.lang.String);
    public static void checkExpressionValueIsNotNull(java.lang.Object, java.lang.String);
    public static void checkNotNullExpressionValue(java.lang.Object, java.lang.String);
    public static void checkReturnedValueIsNotNull(java.lang.Object, java.lang.String, java.lang.String);
    public static void checkReturnedValueIsNotNull(java.lang.Object, java.lang.String);
    public static void checkFieldIsNotNull(java.lang.Object, java.lang.String, java.lang.String);
    public static void checkFieldIsNotNull(java.lang.Object, java.lang.String);
    public static void checkParameterIsNotNull(java.lang.Object, java.lang.String);
    public static void checkNotNullParameter(java.lang.Object, java.lang.String);
}

# Repackage obfuscated classes and normalize source file attributes in R8 output to reduce release DEX size.
-repackageclasses ''
-renamesourcefileattribute SourceFile
