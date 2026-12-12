package com.editora.badge;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.StructLayout;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;

import org.jspecify.annotations.Nullable;

/**
 * Windows has no number on a taskbar button, so a window that a session starts waiting in while it is not in front
 * flashes its button until it comes to the front: user32's {@code FlashWindowEx} with
 * {@code FLASHW_TRAY | FLASHW_TIMERNOFG}, as Windows apps ask for attention, called with the JDK's foreign-function
 * API. The window's handle is Glass's ({@code com.sun.glass.ui.Window#getNativeWindow}, the HWND on Windows), found
 * by its title. FX thread.
 */
final class WindowsTaskbarFlash {

    /** {@code FLASHW_TRAY}: flash the taskbar button. */
    static final int FLASHW_TRAY = 0x2;

    /** {@code FLASHW_TIMERNOFG}: until the window comes to the front. */
    static final int FLASHW_TIMERNOFG = 0xC;

    /** {@code FLASHWINFO}: cbSize, hwnd, dwFlags, uCount, dwTimeout, laid out as on x64 and arm64. */
    static final StructLayout FLASHWINFO = MemoryLayout.structLayout(
            ValueLayout.JAVA_INT.withName("cbSize"),
            MemoryLayout.paddingLayout(4),
            ValueLayout.ADDRESS.withName("hwnd"),
            ValueLayout.JAVA_INT.withName("dwFlags"),
            ValueLayout.JAVA_INT.withName("uCount"),
            ValueLayout.JAVA_INT.withName("dwTimeout"),
            MemoryLayout.paddingLayout(4));

    private static @Nullable MethodHandle flashWindowEx;

    private WindowsTaskbarFlash() {}

    /** Flashes the taskbar button of the window titled {@code title}; nothing when no window has that title. */
    static void flash(String title) throws IOException {
        long hwnd = 0;
        for (com.sun.glass.ui.Window w : com.sun.glass.ui.Window.getWindowsClone()) {
            if (title.equals(w.getTitle()) && !w.isFocused()) {
                hwnd = w.getNativeWindow();
                break;
            }
        }
        if (hwnd == 0) {
            return;
        }
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment info = arena.allocate(FLASHWINFO);
            info.set(ValueLayout.JAVA_INT, 0, (int) FLASHWINFO.byteSize());
            info.set(ValueLayout.ADDRESS, 8, MemorySegment.ofAddress(hwnd));
            info.set(ValueLayout.JAVA_INT, 16, FLASHW_TRAY | FLASHW_TIMERNOFG);
            info.set(ValueLayout.JAVA_INT, 20, 0); // uCount: until the window is in front
            info.set(ValueLayout.JAVA_INT, 24, 0); // dwTimeout: the cursor blink rate
            int ignored = (int) handle().invokeExact(info);
        } catch (Throwable t) {
            throw new IOException("FlashWindowEx failed", t);
        }
    }

    private static MethodHandle handle() {
        MethodHandle h = flashWindowEx;
        if (h == null) {
            SymbolLookup user32 = SymbolLookup.libraryLookup("user32", Arena.global());
            h = Linker.nativeLinker()
                    .downcallHandle(
                            user32.findOrThrow("FlashWindowEx"),
                            FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
            flashWindowEx = h;
        }
        return h;
    }
}
