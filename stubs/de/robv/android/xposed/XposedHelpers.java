package de.robv.android.xposed;
public class XposedHelpers {
    public static Class<?> findClass(String className, ClassLoader cl) { return null; }
    public static XC_MethodHook.Unhook findAndHookMethod(String className, ClassLoader cl, String methodName, Object... parameterTypesAndCallback) { return null; }
    public static XC_MethodHook.Unhook findAndHookMethod(Class<?> clazz, String methodName, Object... parameterTypesAndCallback) { return null; }
    public static Object newInstance(Class<?> clazz, Object... args) { return null; }
    public static int getIntField(Object obj, String name) { return 0; }
    public static Object getObjectField(Object obj, String name) { return null; }
    public static void setObjectField(Object obj, String name, Object value) {}
    public static Object getStaticObjectField(Class<?> clazz, String name) { return null; }
    public static void setStaticObjectField(Class<?> clazz, String name, Object value) {}
    public static Object callStaticMethod(Class<?> clazz, String methodName, Object... args) { return null; }
    public static Object callMethod(Object obj, String methodName, Object... args) { return null; }
    public static void setIntField(Object obj, String name, int value) {}
    public static void setStaticIntField(Class<?> clazz, String name, int value) {}
    public static void setStaticBooleanField(Class<?> clazz, String name, boolean value) {}
    public static void setAdditionalInstanceField(Object obj, String key, Object value) {}
    public static Object getAdditionalInstanceField(Object obj, String key) { return null; }
}
