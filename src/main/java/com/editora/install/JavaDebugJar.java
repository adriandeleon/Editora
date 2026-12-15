package com.editora.install;

/**
 * The file name of the Microsoft <b>java-debug</b> plugin jar, {@code com.microsoft.java.debug.plugin-<version>.jar}:
 * what Install keeps when it unpacks the Java debugger and what the debugger looks for. Pure.
 */
public final class JavaDebugJar {

    /** A java-debug plugin jar is named {@code com.microsoft.java.debug.plugin-<version>.jar}. */
    private static final String PREFIX = "com.microsoft.java.debug.plugin-";

    private static final String SUFFIX = ".jar";

    private JavaDebugJar() {}

    /** True if {@code fileName} looks like a java-debug plugin jar. Pure. */
    public static boolean matches(String fileName) {
        return fileName != null
                && fileName.startsWith(PREFIX)
                && fileName.endsWith(SUFFIX)
                && fileName.length() > PREFIX.length() + SUFFIX.length();
    }

    /** The {@code <version>} part of a plugin jar file name (e.g. {@code 0.53.1}), or {@code ""}. Pure. */
    public static String versionOf(String fileName) {
        if (!matches(fileName)) {
            return "";
        }
        return fileName.substring(PREFIX.length(), fileName.length() - SUFFIX.length());
    }
}
