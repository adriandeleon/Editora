package com.editora.badge;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;

/**
 * The macOS badge: {@code [[[NSApplication sharedApplication] dockTile] setBadgeLabel:@"2"]}, nil to clear, called
 * through the Objective-C runtime with the JDK's foreign-function API (AWT runs headless here, so
 * {@code java.awt.Taskbar} cannot). Each {@code objc_msgSend} is bound with the exact signature of the message it
 * sends, as arm64 requires. AppKit's objects belong to its main thread, which on macOS is the FX thread: called there
 * only.
 */
final class MacDockBadge implements AppBadge.Badge {

    private static final String OBJC = "/usr/lib/libobjc.A.dylib";
    private static final String APPKIT = "/System/Library/Frameworks/AppKit.framework/AppKit";

    private final MethodHandle getClass;
    private final MethodHandle selector;
    /** {@code id objc_msgSend(id, SEL)}. */
    private final MethodHandle send0;
    /** {@code id objc_msgSend(id, SEL, void *)}: one pointer argument (an object or a C string). */
    private final MethodHandle send1;

    private MacDockBadge(MethodHandle getClass, MethodHandle selector, MethodHandle send0, MethodHandle send1) {
        this.getClass = getClass;
        this.selector = selector;
        this.send0 = send0;
        this.send1 = send1;
    }

    /** Binds the Objective-C runtime and loads AppKit; throws when they are missing (not a Mac). */
    static MacDockBadge bind() {
        Linker linker = Linker.nativeLinker();
        SymbolLookup.libraryLookup(APPKIT, Arena.global()); // NSApplication's class is AppKit's
        SymbolLookup objc = SymbolLookup.libraryLookup(OBJC, Arena.global());
        ValueLayout ptr = ValueLayout.ADDRESS;
        MemorySegment msgSend = objc.findOrThrow("objc_msgSend");
        return new MacDockBadge(
                linker.downcallHandle(objc.findOrThrow("objc_getClass"), FunctionDescriptor.of(ptr, ptr)),
                linker.downcallHandle(objc.findOrThrow("sel_registerName"), FunctionDescriptor.of(ptr, ptr)),
                linker.downcallHandle(msgSend, FunctionDescriptor.of(ptr, ptr, ptr)),
                linker.downcallHandle(msgSend, FunctionDescriptor.of(ptr, ptr, ptr, ptr)));
    }

    @Override
    public void show(int count) throws IOException {
        String label = AppBadge.label(count);
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment app =
                    (MemorySegment) send0.invokeExact(object(arena, "NSApplication"), sel(arena, "sharedApplication"));
            MemorySegment tile = (MemorySegment) send0.invokeExact(app, sel(arena, "dockTile"));
            if (app.equals(MemorySegment.NULL) || tile.equals(MemorySegment.NULL)) {
                throw new IOException("no dock tile");
            }
            // An autoreleased NSString: the FX thread's run loop drains its pool.
            MemorySegment text = label == null
                    ? MemorySegment.NULL
                    : (MemorySegment) send1.invokeExact(
                            object(arena, "NSString"), sel(arena, "stringWithUTF8String:"), arena.allocateFrom(label));
            MemorySegment ignored = (MemorySegment) send1.invokeExact(tile, sel(arena, "setBadgeLabel:"), text);
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IOException("Objective-C call failed", t);
        }
    }

    private MemorySegment object(Arena arena, String className) throws Throwable {
        MemorySegment c = (MemorySegment) getClass.invokeExact(arena.allocateFrom(className));
        if (c.equals(MemorySegment.NULL)) {
            throw new IOException("no class " + className);
        }
        return c;
    }

    private MemorySegment sel(Arena arena, String name) throws Throwable {
        return (MemorySegment) selector.invokeExact(arena.allocateFrom(name));
    }
}
