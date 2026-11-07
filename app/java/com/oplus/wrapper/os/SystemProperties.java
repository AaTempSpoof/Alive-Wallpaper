package com.oplus.wrapper.os;

/**
 * Compile-time shim for the ColorOS wrapper the bundled OnePlus carousel needs.
 * The layout manager only reads feature flags, so a missing platform property
 * falls back to the caller-supplied default instead of failing the carousel.
 */
public final class SystemProperties {
    private SystemProperties() {}

    public static String get(String key) {
        return get(key, "");
    }

    public static String get(String key, String fallback) {
        try {
            Class<?> properties = Class.forName("android.os.SystemProperties");
            Object value = properties.getMethod("get", String.class, String.class).invoke(null, key, fallback);
            return value instanceof String ? (String) value : fallback;
        } catch (Throwable unavailable) {
            return fallback;
        }
    }

    public static int getInt(String key, int fallback) {
        try {
            String value = get(key, null);
            return value == null ? fallback : Integer.parseInt(value.trim());
        } catch (Throwable unavailable) {
            return fallback;
        }
    }

    public static long getLong(String key, long fallback) {
        try {
            String value = get(key, null);
            return value == null ? fallback : Long.parseLong(value.trim());
        } catch (Throwable unavailable) {
            return fallback;
        }
    }

    public static boolean getBoolean(String key, boolean fallback) {
        try {
            String value = get(key, null);
            if (value == null) return fallback;
            value = value.trim();
            if ("1".equals(value) || "true".equalsIgnoreCase(value)) return true;
            if ("0".equals(value) || "false".equalsIgnoreCase(value)) return false;
            return fallback;
        } catch (Throwable unavailable) {
            return fallback;
        }
    }
}
