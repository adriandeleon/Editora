package com.editora.power;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;

/**
 * An IOKit power assertion: {@code IOPMAssertionCreateWithName(kIOPMAssertionTypePreventUserIdleSystemSleep,
 * kIOPMAssertionLevelOn, "Editora: an agent is working", &id)}, let go by {@code IOPMAssertionRelease(id)}, called
 * with the JDK's foreign-function API. The display may still sleep; the system does not idle-sleep, and
 * {@code pmset -g assertions} lists the hold. Called on the inhibitor's thread only.
 */
final class MacSleepLock implements SleepInhibitor.Lock {

    /** {@code kIOPMAssertionTypePreventUserIdleSystemSleep}'s string value. */
    static final String TYPE = "PreventUserIdleSystemSleep";

    /** The name {@code pmset -g assertions} shows. */
    static final String NAME = "Editora: an agent is working";

    /** {@code kIOPMAssertionLevelOn}. */
    private static final int LEVEL_ON = 255;

    /** {@code kCFStringEncodingUTF8}. */
    private static final int UTF8 = 0x08000100;

    private static final String IOKIT = "/System/Library/Frameworks/IOKit.framework/IOKit";
    private static final String CORE_FOUNDATION = "/System/Library/Frameworks/CoreFoundation.framework/CoreFoundation";

    private final MethodHandle createString;
    private final MethodHandle release;
    private final MethodHandle createAssertion;
    private final MethodHandle releaseAssertion;

    /** The assertion's id while held, else 0 ({@code kIOPMNullAssertionID}). */
    private int id;

    private MacSleepLock(
            MethodHandle createString,
            MethodHandle release,
            MethodHandle createAssertion,
            MethodHandle releaseAssertion) {
        this.createString = createString;
        this.release = release;
        this.createAssertion = createAssertion;
        this.releaseAssertion = releaseAssertion;
    }

    /** Binds IOKit's and CoreFoundation's calls; throws when they are missing (not a Mac). */
    static MacSleepLock bind() {
        Linker linker = Linker.nativeLinker();
        SymbolLookup iokit = SymbolLookup.libraryLookup(IOKIT, Arena.global());
        SymbolLookup cf = SymbolLookup.libraryLookup(CORE_FOUNDATION, Arena.global());
        ValueLayout ptr = ValueLayout.ADDRESS;
        ValueLayout.OfInt u32 = ValueLayout.JAVA_INT;
        return new MacSleepLock(
                // CFStringRef CFStringCreateWithCString(CFAllocatorRef, const char *, CFStringEncoding)
                linker.downcallHandle(
                        cf.findOrThrow("CFStringCreateWithCString"), FunctionDescriptor.of(ptr, ptr, ptr, u32)),
                linker.downcallHandle(cf.findOrThrow("CFRelease"), FunctionDescriptor.ofVoid(ptr)),
                // IOReturn IOPMAssertionCreateWithName(CFStringRef, IOPMAssertionLevel, CFStringRef, IOPMAssertionID *)
                linker.downcallHandle(
                        iokit.findOrThrow("IOPMAssertionCreateWithName"),
                        FunctionDescriptor.of(u32, ptr, u32, ptr, ptr)),
                linker.downcallHandle(iokit.findOrThrow("IOPMAssertionRelease"), FunctionDescriptor.of(u32, u32)));
    }

    @Override
    public void acquire() throws IOException {
        if (id != 0) {
            return;
        }
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment type = cfString(arena, TYPE);
            MemorySegment name = cfString(arena, NAME);
            try {
                MemorySegment idOut = arena.allocate(ValueLayout.JAVA_INT);
                int r = (int) createAssertion.invokeExact(type, LEVEL_ON, name, idOut);
                if (r != 0) {
                    throw new IOException("IOPMAssertionCreateWithName returned 0x" + Integer.toHexString(r));
                }
                id = idOut.get(ValueLayout.JAVA_INT, 0);
            } finally {
                release.invokeExact(type);
                release.invokeExact(name);
            }
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IOException("IOKit call failed", t);
        }
    }

    private MemorySegment cfString(Arena arena, String s) throws Throwable {
        MemorySegment cf = (MemorySegment) createString.invokeExact(MemorySegment.NULL, arena.allocateFrom(s), UTF8);
        if (cf.equals(MemorySegment.NULL)) {
            throw new IOException("CFStringCreateWithCString failed");
        }
        return cf;
    }

    @Override
    public void release() throws IOException {
        int held = id;
        if (held == 0) {
            return;
        }
        id = 0;
        int r;
        try {
            r = (int) releaseAssertion.invokeExact(held);
        } catch (Throwable t) {
            throw new IOException("IOPMAssertionRelease failed", t);
        }
        if (r != 0) {
            throw new IOException("IOPMAssertionRelease returned 0x" + Integer.toHexString(r));
        }
    }
}
