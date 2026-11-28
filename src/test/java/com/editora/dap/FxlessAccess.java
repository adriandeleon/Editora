package com.editora.dap;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.List;

/** Reaches DapManager's private static classpath parser (same package, reflection-free API not warranted). */
final class FxlessAccess {
    private FxlessAccess() {}

    static void parseClasspath(Object res, List<String> modulepaths, List<String> classpaths) {
        try {
            Method m = DapManager.class.getDeclaredMethod("parseClasspath", Object.class, List.class, List.class);
            m.setAccessible(true);
            m.invoke(null, res, modulepaths, classpaths);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("parseClasspath is the contract under test", e);
        }
    }

    /** The same, for a reply meant to be one string ({@code vscode.java.resolveJavaExecutable}'s path). */
    static String asString(Object res) {
        try {
            Method m = DapManager.class.getDeclaredMethod("asString", Object.class);
            m.setAccessible(true);
            return (String) m.invoke(null, res);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("asString is the contract under test", e);
        }
    }

    /** The same, for {@code vscode.java.resolveMainClass}'s reply. */
    @SuppressWarnings("unchecked")
    static List<DapManager.MainClassOption> parseMainClasses(Object res) {
        try {
            Method m = DapManager.class.getDeclaredMethod("parseMainClasses", Object.class);
            m.setAccessible(true);
            return (List<DapManager.MainClassOption>) m.invoke(null, res);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("parseMainClasses is the contract under test", e);
        }
    }

    /** The folder of compiled classes the current launch keeps ({@code null}: none). */
    static Path compilationDirectory(DapManager dap) {
        try {
            Field f = DapManager.class.getDeclaredField("compilationDirectory");
            f.setAccessible(true);
            return (Path) f.get(dap);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("compilationDirectory is the state under test", e);
        }
    }
}
