package com.editora.tray;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.jspecify.annotations.Nullable;

/**
 * The macOS tray: an {@code NSStatusItem} in the menu bar, called through the Objective-C runtime with the JDK's
 * foreign-function API (AWT runs headless, so not AWT's tray), as {@code badge.MacDockBadge} reaches the dock. Its
 * picture is a template image, which macOS colors to match the bar, with the waiting count as the button's title; a
 * click opens its menu, as menu-bar items do. The menu's items call {@code editoraChoose:} on a small class made at
 * run time ({@value #TARGET_CLASS}) whose method is an upcall.
 *
 * <p>AppKit's objects belong to its main thread, which on macOS is the FX thread: everything here runs there, and so
 * does {@link Events#chosen}. Notifications stay {@code DesktopNotifier}'s.
 */
public final class MacStatusItem implements Tray {

    private static final Logger LOG = Logger.getLogger(MacStatusItem.class.getName());

    private static final String OBJC = "/usr/lib/libobjc.A.dylib";
    private static final String APPKIT = "/System/Library/Frameworks/AppKit.framework/AppKit";

    /** The class whose instances the menu items call. Made once per process. */
    static final String TARGET_CLASS = "EditoraTrayTarget";

    /** {@code NSVariableStatusItemLength}. */
    static final double VARIABLE_LENGTH = -1.0;

    /** {@code NSImageLeft}: the picture left of the count. */
    static final long IMAGE_LEFT = 2;

    /** The picture's size in points; drawn at twice that for a Retina bar. */
    static final int POINTS = 18;

    private static final ValueLayout P = ValueLayout.ADDRESS;
    private static final MemoryLayout NSSIZE =
            MemoryLayout.structLayout(ValueLayout.JAVA_DOUBLE, ValueLayout.JAVA_DOUBLE);

    /** The tray the menu's items speak to: one at a time, as there is one ADE window. */
    private static volatile @Nullable MacStatusItem current;

    private static @Nullable Runtime runtime;

    private final Events events;
    private final Runtime rt;
    private final MemorySegment bar;
    private final MemorySegment item;
    private final MemorySegment target;
    private @Nullable TrayView shown;
    private boolean disposed;

    private MacStatusItem(Events events, Runtime rt, MemorySegment bar, MemorySegment item, MemorySegment target) {
        this.events = events;
        this.rt = rt;
        this.bar = bar;
        this.item = item;
        this.target = target;
    }

    /** Puts an empty item in the menu bar. FX thread. Throws when the runtime or AppKit refuses. */
    static MacStatusItem create(Events events) throws IOException {
        Runtime rt = Runtime.get();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment target = rt.send(rt.send(rt.targetClass(), rt.sel(arena, "alloc")), rt.sel(arena, "init"));
            MemorySegment bar = rt.send(rt.cls(arena, "NSStatusBar"), rt.sel(arena, "systemStatusBar"));
            MemorySegment item = rt.sendDouble(bar, rt.sel(arena, "statusItemWithLength:"), VARIABLE_LENGTH);
            if (item.equals(MemorySegment.NULL)) {
                throw new IOException("NSStatusBar gave no item");
            }
            rt.send(item, rt.sel(arena, "retain")); // the bar does not keep it
            MacStatusItem tray = new MacStatusItem(events, rt, bar, item, target);
            current = tray;
            events.availability(true, "");
            return tray;
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IOException("NSStatusItem not made", t);
        }
    }

    @Override
    public void show(TrayView view) {
        if (disposed || view.equals(shown)) {
            return;
        }
        TrayView before = shown;
        shown = view;
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment button = rt.send(item, rt.sel(arena, "button"));
            if (before == null || before.state() != view.state() || before.waiting() != view.waiting()) {
                int px = POINTS * 2;
                byte[] png = TrayImages.png(TrayImages.template(view.state(), px), px);
                MemorySegment data = rt.sendBytes(
                        rt.cls(arena, "NSData"),
                        rt.sel(arena, "dataWithBytes:length:"),
                        arena.allocateFrom(ValueLayout.JAVA_BYTE, png),
                        png.length);
                MemorySegment image = rt.send(
                        rt.send(rt.cls(arena, "NSImage"), rt.sel(arena, "alloc")),
                        rt.sel(arena, "initWithData:"),
                        data);
                if (!image.equals(MemorySegment.NULL)) {
                    MemorySegment size = arena.allocate(NSSIZE);
                    size.set(ValueLayout.JAVA_DOUBLE, 0, POINTS);
                    size.set(ValueLayout.JAVA_DOUBLE, 8, POINTS);
                    rt.sendSize(image, rt.sel(arena, "setSize:"), size);
                    rt.sendFlag(image, rt.sel(arena, "setTemplate:"), true);
                    rt.send(button, rt.sel(arena, "setImage:"), image);
                    rt.send(image, rt.sel(arena, "release"));
                }
                rt.sendLong(button, rt.sel(arena, "setImagePosition:"), IMAGE_LEFT);
                String count = TrayImages.badge(view.waiting());
                rt.send(button, rt.sel(arena, "setTitle:"), rt.string(arena, count.isEmpty() ? "" : " " + count));
            }
            rt.send(button, rt.sel(arena, "setToolTip:"), rt.string(arena, view.tooltip()));
            if (before == null || !before.items().equals(view.items())) {
                rt.send(item, rt.sel(arena, "setMenu:"), menu(arena, view.items()));
            }
        } catch (Throwable t) {
            LOG.log(Level.FINE, "Menu bar item not updated", t);
        }
    }

    /** A new menu of {@code items}, autoreleased (the item keeps it). */
    private MemorySegment menu(Arena arena, List<TrayView.Item> items) throws Throwable {
        MemorySegment menu = rt.send(
                rt.send(rt.cls(arena, "NSMenu"), rt.sel(arena, "alloc")),
                rt.sel(arena, "initWithTitle:"),
                rt.string(arena, ""));
        rt.sendFlag(menu, rt.sel(arena, "setAutoenablesItems:"), false);
        MemorySegment choose = rt.sel(arena, "editoraChoose:");
        for (TrayView.Item entry : items) {
            if (entry.separator()) {
                rt.send(
                        menu,
                        rt.sel(arena, "addItem:"),
                        rt.send(rt.cls(arena, "NSMenuItem"), rt.sel(arena, "separatorItem")));
                continue;
            }
            MemorySegment mi = rt.sendTitled(
                    rt.send(rt.cls(arena, "NSMenuItem"), rt.sel(arena, "alloc")),
                    rt.sel(arena, "initWithTitle:action:keyEquivalent:"),
                    rt.string(arena, entry.label()),
                    entry.enabled() ? choose : MemorySegment.NULL,
                    rt.string(arena, ""));
            if (entry.enabled()) {
                rt.send(mi, rt.sel(arena, "setTarget:"), target);
            }
            rt.sendLong(mi, rt.sel(arena, "setTag:"), entry.id());
            rt.sendFlag(mi, rt.sel(arena, "setEnabled:"), entry.enabled());
            rt.send(menu, rt.sel(arena, "addItem:"), mi);
            rt.send(mi, rt.sel(arena, "release"));
        }
        rt.send(menu, rt.sel(arena, "autorelease"));
        return menu;
    }

    @Override
    public void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        if (current == this) {
            current = null;
        }
        try (Arena arena = Arena.ofConfined()) {
            rt.send(bar, rt.sel(arena, "removeStatusItem:"), item);
            rt.send(item, rt.sel(arena, "release"));
            rt.send(target, rt.sel(arena, "release"));
        } catch (Throwable t) {
            LOG.log(Level.FINE, "Menu bar item not removed", t);
        }
    }

    @Override
    public String backend() {
        return "appkit";
    }

    /** {@code -[EditoraTrayTarget editoraChoose:]}: a menu item was chosen. Never throws (an upcall). */
    @SuppressWarnings("unused") // an upcall
    private static void choose(MemorySegment self, MemorySegment cmd, MemorySegment sender) {
        try {
            MacStatusItem tray = current;
            Runtime rt = runtime;
            if (tray == null || rt == null) {
                return;
            }
            long tag;
            try (Arena arena = Arena.ofConfined()) {
                tag = rt.sendLongResult(sender, rt.sel(arena, "tag"));
            }
            tray.events.chosen((int) tag);
        } catch (Throwable t) {
            LOG.log(Level.FINE, "Menu bar choice not handled", t);
        }
    }

    /** The Objective-C runtime's calls, bound once per process. */
    private static final class Runtime {

        private final MethodHandle getClass;
        private final MethodHandle selector;
        private final MethodHandle send0;
        private final MethodHandle send1;
        private final MethodHandle sendDouble;
        private final MethodHandle sendFlag;
        private final MethodHandle sendLong;
        private final MethodHandle sendLongResult;
        private final MethodHandle sendSize;
        private final MethodHandle sendBytes;
        private final MethodHandle sendTitled;
        private final MethodHandle allocateClassPair;
        private final MethodHandle addMethod;
        private final MethodHandle registerClassPair;

        private Runtime(SymbolLookup objc) {
            Linker linker = Linker.nativeLinker();
            MemorySegment msgSend = objc.findOrThrow("objc_msgSend");
            getClass = linker.downcallHandle(objc.findOrThrow("objc_getClass"), FunctionDescriptor.of(P, P));
            selector = linker.downcallHandle(objc.findOrThrow("sel_registerName"), FunctionDescriptor.of(P, P));
            send0 = linker.downcallHandle(msgSend, FunctionDescriptor.of(P, P, P));
            send1 = linker.downcallHandle(msgSend, FunctionDescriptor.of(P, P, P, P));
            sendDouble = linker.downcallHandle(msgSend, FunctionDescriptor.of(P, P, P, ValueLayout.JAVA_DOUBLE));
            sendFlag = linker.downcallHandle(msgSend, FunctionDescriptor.ofVoid(P, P, ValueLayout.JAVA_BYTE));
            sendLong = linker.downcallHandle(msgSend, FunctionDescriptor.ofVoid(P, P, ValueLayout.JAVA_LONG));
            sendLongResult = linker.downcallHandle(msgSend, FunctionDescriptor.of(ValueLayout.JAVA_LONG, P, P));
            sendSize = linker.downcallHandle(msgSend, FunctionDescriptor.ofVoid(P, P, NSSIZE));
            sendBytes = linker.downcallHandle(msgSend, FunctionDescriptor.of(P, P, P, P, ValueLayout.JAVA_LONG));
            sendTitled = linker.downcallHandle(msgSend, FunctionDescriptor.of(P, P, P, P, P, P));
            allocateClassPair = linker.downcallHandle(
                    objc.findOrThrow("objc_allocateClassPair"), FunctionDescriptor.of(P, P, P, ValueLayout.JAVA_LONG));
            addMethod = linker.downcallHandle(
                    objc.findOrThrow("class_addMethod"), FunctionDescriptor.of(ValueLayout.JAVA_BYTE, P, P, P, P));
            registerClassPair =
                    linker.downcallHandle(objc.findOrThrow("objc_registerClassPair"), FunctionDescriptor.ofVoid(P));
        }

        static synchronized Runtime get() throws IOException {
            Runtime rt = runtime;
            if (rt == null) {
                try {
                    SymbolLookup.libraryLookup(APPKIT, Arena.global()); // NSStatusBar is AppKit's
                    rt = new Runtime(SymbolLookup.libraryLookup(OBJC, Arena.global()));
                } catch (RuntimeException e) {
                    throw new IOException("the Objective-C runtime or AppKit cannot be bound", e);
                }
                runtime = rt;
            }
            return rt;
        }

        /** {@value #TARGET_CLASS}, made and registered the first time. */
        MemorySegment targetClass() throws Throwable {
            try (Arena arena = Arena.ofConfined()) {
                MemorySegment existing = (MemorySegment) getClass.invokeExact(arena.allocateFrom(TARGET_CLASS));
                if (!existing.equals(MemorySegment.NULL)) {
                    return existing;
                }
                MemorySegment made = (MemorySegment)
                        allocateClassPair.invokeExact(cls(arena, "NSObject"), arena.allocateFrom(TARGET_CLASS), 0L);
                if (made.equals(MemorySegment.NULL)) {
                    throw new IOException("objc_allocateClassPair failed");
                }
                MethodHandle choose = MethodHandles.lookup()
                        .findStatic(
                                MacStatusItem.class,
                                "choose",
                                MethodType.methodType(
                                        void.class, MemorySegment.class, MemorySegment.class, MemorySegment.class));
                // In the global arena: the class outlives any one tray.
                MemorySegment imp =
                        Linker.nativeLinker().upcallStub(choose, FunctionDescriptor.ofVoid(P, P, P), Arena.global());
                byte added = (byte)
                        addMethod.invokeExact(made, sel(arena, "editoraChoose:"), imp, arena.allocateFrom("v@:@"));
                if (added == 0) {
                    throw new IOException("class_addMethod failed");
                }
                registerClassPair.invokeExact(made);
                return made;
            }
        }

        MemorySegment cls(Arena arena, String name) throws Throwable {
            MemorySegment c = (MemorySegment) getClass.invokeExact(arena.allocateFrom(name));
            if (c.equals(MemorySegment.NULL)) {
                throw new IOException("no class " + name);
            }
            return c;
        }

        MemorySegment sel(Arena arena, String name) throws Throwable {
            return (MemorySegment) selector.invokeExact(arena.allocateFrom(name));
        }

        /** An autoreleased {@code NSString}. */
        MemorySegment string(Arena arena, String text) throws Throwable {
            return send(cls(arena, "NSString"), sel(arena, "stringWithUTF8String:"), arena.allocateFrom(text));
        }

        MemorySegment send(MemorySegment receiver, MemorySegment sel) throws Throwable {
            return (MemorySegment) send0.invokeExact(receiver, sel);
        }

        MemorySegment send(MemorySegment receiver, MemorySegment sel, MemorySegment arg) throws Throwable {
            return (MemorySegment) send1.invokeExact(receiver, sel, arg);
        }

        MemorySegment sendDouble(MemorySegment receiver, MemorySegment sel, double arg) throws Throwable {
            return (MemorySegment) sendDouble.invokeExact(receiver, sel, arg);
        }

        void sendFlag(MemorySegment receiver, MemorySegment sel, boolean arg) throws Throwable {
            sendFlag.invokeExact(receiver, sel, (byte) (arg ? 1 : 0));
        }

        void sendLong(MemorySegment receiver, MemorySegment sel, long arg) throws Throwable {
            sendLong.invokeExact(receiver, sel, arg);
        }

        long sendLongResult(MemorySegment receiver, MemorySegment sel) throws Throwable {
            return (long) sendLongResult.invokeExact(receiver, sel);
        }

        void sendSize(MemorySegment receiver, MemorySegment sel, MemorySegment size) throws Throwable {
            sendSize.invokeExact(receiver, sel, size);
        }

        MemorySegment sendBytes(MemorySegment receiver, MemorySegment sel, MemorySegment bytes, long length)
                throws Throwable {
            return (MemorySegment) sendBytes.invokeExact(receiver, sel, bytes, length);
        }

        MemorySegment sendTitled(
                MemorySegment receiver, MemorySegment sel, MemorySegment title, MemorySegment action, MemorySegment key)
                throws Throwable {
            return (MemorySegment) sendTitled.invokeExact(receiver, sel, title, action, key);
        }
    }
}
