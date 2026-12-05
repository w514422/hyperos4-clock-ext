package de.robv.android.xposed;
public class XposedBridge {
    public static void log(String text) {}
    public static void log(Throwable t) {}
    public static void hookAllConstructors(Class<?> hookClass, XC_MethodHook hook) { }
    public static XC_MethodHook.Unhook hookAllMethods(Class<?> hookClass, String methodName, XC_MethodHook hook) { return null; }
}
