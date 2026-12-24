package com.editora.tray;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.jspecify.annotations.Nullable;

/**
 * The Linux tray: a StatusNotifierItem on the session bus, its menu a {@code com.canonical.dbusmenu} object, served
 * through libsystemd's sd-bus ({@link SdBus}). KDE Plasma shows it, and GNOME Shell with the AppIndicator extension
 * (Ubuntu's default); stock GNOME Shell has no StatusNotifierWatcher, and the tray then says it is unavailable. The
 * legacy XEmbed tray is not spoken: GNOME dropped it and Wayland never had it.
 *
 * <p>One daemon thread, {@value #THREAD}, owns the connection: it serves the panel's calls, sends the signals that say
 * the icon changed, and waits on the bus's file descriptor and an {@code eventfd} together, so a {@link #show} from the
 * FX thread wakes it at once and an idle tray costs no wake-ups. When the watcher goes (a GNOME Shell restart) the
 * tray says it is unavailable, and when one comes back it registers again and says so.
 */
public final class LinuxStatusNotifier implements Tray {

    private static final Logger LOG = Logger.getLogger(LinuxStatusNotifier.class.getName());

    /** The bus thread's name. */
    static final String THREAD = "editora-tray";

    /** How long the start-up calls wait for the bus: 5 s, in microseconds. */
    private static final long CALL_TIMEOUT_MICROS = 5_000_000L;

    /** Each tray in this process takes a name of its own: a tray turned off and on again does not reuse one. */
    private static final AtomicInteger INSTANCES = new AtomicInteger();

    private static final int POLLIN = 1;
    private static final int EFD_CLOEXEC = 0x80000;
    private static final int EFD_NONBLOCK = 0x800;
    private static final int CLOCK_MONOTONIC = 1;

    private final Events events;
    private final @Nullable String address;
    private final String busName;
    private final Thread thread;
    private final ConcurrentLinkedQueue<Runnable> tasks = new ConcurrentLinkedQueue<>();
    /** The upcall stubs, alive while the thread is. */
    private final Arena stubs = Arena.ofShared();

    /** libc's calls, bound on the bus thread (binding them costs the FX thread nothing). */
    private @Nullable Libc libc;

    private final Object wakeLock = new Object();
    /** The eventfd that wakes the thread; -1 until it is made and once it is closed. */
    private volatile int wake = -1;

    private volatile boolean stopping;
    /** The view last handed to {@link #show}: compared on the caller's thread, so an unchanged view costs nothing. */
    private volatile @Nullable TrayView handed;

    // The bus thread's own state.
    private @Nullable SdBus bus;
    private SniWire.Item item = new SniWire.Item("Active", "", List.of());
    private List<TrayView.Item> items = List.of();
    private int revision = 1;
    private @Nullable MemorySegment registered;

    private LinuxStatusNotifier(Events events, @Nullable String address) {
        this.events = events;
        this.address = address;
        this.busName =
                "org.kde.StatusNotifierItem-" + ProcessHandle.current().pid() + "-" + INSTANCES.incrementAndGet();
        this.thread = new Thread(this::run, THREAD);
        this.thread.setDaemon(true);
    }

    /**
     * Starts the tray on its own thread, on the session bus or on the bus at {@code address} (a test's). Returns at
     * once: the thread binds libsystemd and libc, so the FX thread pays nothing, and whether a panel took the icon (or
     * why not: no libsystemd, no watcher) comes later, as {@link Events#availability}.
     */
    static LinuxStatusNotifier start(Events events, @Nullable String address) {
        LinuxStatusNotifier tray = new LinuxStatusNotifier(events, address);
        tray.thread.start();
        return tray;
    }

    /** The well-known name the item is served under. */
    String busName() {
        return busName;
    }

    @Override
    public void show(TrayView view) {
        if (view.equals(handed)) {
            return;
        }
        handed = view;
        submit(() -> apply(view));
    }

    @Override
    public void dispose() {
        stopping = true;
        wakeUp();
    }

    @Override
    public String backend() {
        return "sni";
    }

    /** Whether the bus thread has ended. A test seam. */
    boolean ended() {
        return !thread.isAlive();
    }

    private void submit(Runnable task) {
        tasks.add(task);
        wakeUp();
    }

    /**
     * Wakes the bus thread. Under {@link #wakeLock}, which the thread also holds to close the eventfd: a write to a
     * closed descriptor's number could land in whatever file the number went to next.
     */
    private void wakeUp() {
        synchronized (wakeLock) {
            int fd = wake;
            Libc c = libc;
            if (fd >= 0 && c != null) {
                c.signal(fd);
            }
        }
    }

    // ---- the bus thread ----

    private void run() {
        SdBus opened = null;
        Libc c = null;
        try {
            c = Libc.bind();
            libc = c;
            SdBus.functions(); // libsystemd present, or no tray
            synchronized (wakeLock) {
                wake = c.eventfd();
            }
            opened = SdBus.connect(address);
            bus = opened;
            MethodHandles.Lookup lookup = MethodHandles.lookup();
            MethodType handlerType =
                    MethodType.methodType(int.class, MemorySegment.class, MemorySegment.class, MemorySegment.class);
            MemorySegment onItem = SdBus.handler(
                    lookup.findVirtual(LinuxStatusNotifier.class, "onItem", handlerType)
                            .bindTo(this),
                    stubs);
            MemorySegment onMenu = SdBus.handler(
                    lookup.findVirtual(LinuxStatusNotifier.class, "onMenu", handlerType)
                            .bindTo(this),
                    stubs);
            MemorySegment onOwner = SdBus.handler(
                    lookup.findVirtual(LinuxStatusNotifier.class, "onOwnerChanged", handlerType)
                            .bindTo(this),
                    stubs);
            registered = SdBus.handler(
                    lookup.findVirtual(LinuxStatusNotifier.class, "onRegistered", handlerType)
                            .bindTo(this),
                    stubs);
            opened.addObject(SniWire.ITEM_PATH, onItem);
            opened.addObject(SniWire.MENU_PATH, onMenu);
            opened.requestName(busName);
            opened.addMatch(
                    "type='signal',sender='org.freedesktop.DBus',interface='org.freedesktop.DBus',"
                            + "member='NameOwnerChanged',arg0='" + SniWire.WATCHER + "'",
                    onOwner);
            if (watcherPresent(opened)) {
                register();
            } else {
                events.availability(
                        false,
                        "no StatusNotifierWatcher on the session bus (KDE has one; GNOME Shell"
                                + " needs the AppIndicator extension)");
            }
            loop(opened, c);
        } catch (Throwable t) {
            LOG.log(Level.INFO, "The tray icon stopped", t);
            events.availability(false, t.getMessage() == null ? t.toString() : t.getMessage());
        } finally {
            if (opened != null) {
                opened.close();
            }
            bus = null;
            synchronized (wakeLock) {
                int fd = wake;
                wake = -1;
                if (fd >= 0 && c != null) {
                    c.close(fd);
                }
            }
            stubs.close();
        }
    }

    private void loop(SdBus bus, Libc libc) throws IOException {
        int fd = bus.fd();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment fds = arena.allocate(Libc.POLLFD, 2);
            while (!stopping) {
                Runnable task;
                while ((task = tasks.poll()) != null) {
                    task.run();
                }
                int r = bus.process();
                if (r < 0) {
                    throw new IOException("the session bus went away: errno " + -r);
                }
                if (r > 0) {
                    continue;
                }
                bus.flush();
                fds.set(ValueLayout.JAVA_INT, 0, fd);
                fds.set(ValueLayout.JAVA_SHORT, 4, (short) bus.events());
                fds.set(ValueLayout.JAVA_SHORT, 6, (short) 0);
                fds.set(ValueLayout.JAVA_INT, 8, wake);
                fds.set(ValueLayout.JAVA_SHORT, 12, (short) POLLIN);
                fds.set(ValueLayout.JAVA_SHORT, 14, (short) 0);
                libc.poll(fds, waitMillis(bus.timeout(), libc.monotonicMicros()));
                if ((fds.get(ValueLayout.JAVA_SHORT, 14) & POLLIN) != 0) {
                    libc.drain(wake);
                }
            }
        }
    }

    /**
     * How long to wait for input before the bus needs {@code process} again: until {@code deadline} (CLOCK_MONOTONIC
     * microseconds; -1 is none, wait as long as it takes), from {@code now}. Pure.
     */
    static int waitMillis(long deadline, long now) {
        if (deadline == -1L) {
            return -1;
        }
        long micros = deadline - now;
        if (micros <= 0) {
            return 0;
        }
        return (int) Math.min(Integer.MAX_VALUE, (micros + 999) / 1000);
    }

    private boolean watcherPresent(SdBus bus) throws IOException {
        MemorySegment call = bus.newMethodCall(
                "org.freedesktop.DBus", "/org/freedesktop/DBus", "org.freedesktop.DBus", "NameHasOwner");
        SdBus.Out out = bus.out(call);
        try {
            out.string(SniWire.WATCHER);
        } finally {
            out.release();
        }
        MemorySegment reply = bus.call(call, CALL_TIMEOUT_MICROS);
        try {
            return bus.readBool(reply);
        } finally {
            bus.unref(reply);
        }
    }

    /** Asks the watcher to show the item; {@link #onRegistered} hears whether it did. */
    private void register() throws IOException {
        SdBus b = Objects.requireNonNull(bus);
        MemorySegment call =
                b.newMethodCall(SniWire.WATCHER, SniWire.WATCHER_PATH, SniWire.WATCHER, "RegisterStatusNotifierItem");
        SdBus.Out out = b.out(call);
        try {
            out.string(busName);
        } finally {
            out.release();
        }
        b.callAsync(call, Objects.requireNonNull(registered));
    }

    /** A new view: the icon, the tooltip and the menu, and the signals that tell the panel. */
    private void apply(TrayView view) {
        SdBus b = bus;
        if (b == null) {
            return;
        }
        String oldStatus = item.status();
        boolean menuChanged = !view.items().equals(items);
        List<SniWire.Pixmap> icons = new ArrayList<>();
        for (int size : SniWire.ICON_SIZES) {
            icons.add(
                    new SniWire.Pixmap(size, SniWire.pixmapBytes(TrayImages.argb(view.state(), view.waiting(), size))));
        }
        item = new SniWire.Item(SniWire.status(view.state()), view.tooltip(), List.copyOf(icons));
        items = view.items();
        try {
            signal(b, SniWire.ITEM_PATH, SniWire.ITEM_INTERFACE, "NewIcon");
            signal(b, SniWire.ITEM_PATH, SniWire.ITEM_INTERFACE, "NewAttentionIcon");
            signal(b, SniWire.ITEM_PATH, SniWire.ITEM_INTERFACE, "NewToolTip");
            if (!item.status().equals(oldStatus)) {
                MemorySegment m = b.newSignal(SniWire.ITEM_PATH, SniWire.ITEM_INTERFACE, "NewStatus");
                SdBus.Out out = b.out(m);
                try {
                    out.string(item.status());
                } finally {
                    out.release();
                }
                b.sendAndUnref(m);
            }
            if (menuChanged) {
                revision++;
                MemorySegment m = b.newSignal(SniWire.MENU_PATH, SniWire.MENU_INTERFACE, "LayoutUpdated");
                SdBus.Out out = b.out(m);
                try {
                    out.uint32(revision);
                    out.int32(SniWire.ROOT);
                } finally {
                    out.release();
                }
                b.sendAndUnref(m);
            }
        } catch (IOException e) {
            LOG.log(Level.FINE, "Tray icon update not sent", e);
        }
    }

    private static void signal(SdBus b, String path, String iface, String member) throws IOException {
        b.sendAndUnref(b.newSignal(path, iface, member));
    }

    /** The item's method calls. Never throws: an exception out of an upcall would end the JVM. */
    @SuppressWarnings("unused") // an upcall
    private int onItem(MemorySegment m, MemorySegment userdata, MemorySegment error) {
        SdBus b = bus;
        if (b == null || !b.isMethodCall(m)) {
            return 0;
        }
        try {
            String iface = b.interfaceOf(m);
            String member = b.memberOf(m);
            switch (iface + "." + member) {
                case SniWire.PROPERTIES + ".Get" -> {
                    String of = b.readString(m);
                    String name = b.readString(m);
                    MemorySegment reply = b.newMethodReturn(m);
                    SdBus.Out out = b.out(reply);
                    try {
                        if (!of.equals(SniWire.ITEM_INTERFACE) || !SniWire.itemProperty(out, name, item)) {
                            b.unref(reply);
                            return b.fail(error, "org.freedesktop.DBus.Error.UnknownProperty", "No property " + name);
                        }
                    } finally {
                        out.release();
                    }
                    b.sendAndUnref(reply);
                }
                case SniWire.PROPERTIES + ".GetAll" -> {
                    String of = b.readString(m);
                    reply(b, m, out -> {
                        if (of.equals(SniWire.ITEM_INTERFACE) || of.isEmpty()) {
                            SniWire.itemProperties(out, item);
                        } else {
                            out.open('a', "{sv}");
                            out.close();
                        }
                    });
                }
                case SniWire.PROPERTIES + ".Set" -> {
                    return b.fail(
                            error,
                            "org.freedesktop.DBus.Error.PropertyReadOnly",
                            "The item's properties are read-only");
                }
                case SniWire.INTROSPECTABLE + ".Introspect" -> reply(b, m, out -> out.string(SniWire.ITEM_XML));
                case SniWire.ITEM_INTERFACE + ".Activate", SniWire.ITEM_INTERFACE + ".SecondaryActivate" -> {
                    reply(b, m, out -> {});
                    events.activated();
                }
                case SniWire.ITEM_INTERFACE + ".ContextMenu",
                        SniWire.ITEM_INTERFACE + ".Scroll",
                        SniWire.ITEM_INTERFACE + ".ProvideXdgActivationToken" -> reply(b, m, out -> {});
                default -> {
                    return 0;
                }
            }
            return 1;
        } catch (Throwable t) {
            LOG.log(Level.FINE, "Tray item call failed", t);
            return b.fail(error, "org.freedesktop.DBus.Error.Failed", String.valueOf(t.getMessage()));
        }
    }

    /** The menu's method calls. Never throws. */
    @SuppressWarnings("unused") // an upcall
    private int onMenu(MemorySegment m, MemorySegment userdata, MemorySegment error) {
        SdBus b = bus;
        if (b == null || !b.isMethodCall(m)) {
            return 0;
        }
        try {
            String iface = b.interfaceOf(m);
            String member = b.memberOf(m);
            List<TrayView.Item> menu = items;
            switch (iface + "." + member) {
                case SniWire.PROPERTIES + ".Get" -> {
                    String of = b.readString(m);
                    String name = b.readString(m);
                    MemorySegment reply = b.newMethodReturn(m);
                    SdBus.Out out = b.out(reply);
                    try {
                        if (!of.equals(SniWire.MENU_INTERFACE) || !SniWire.menuProperty(out, name)) {
                            b.unref(reply);
                            return b.fail(error, "org.freedesktop.DBus.Error.UnknownProperty", "No property " + name);
                        }
                    } finally {
                        out.release();
                    }
                    b.sendAndUnref(reply);
                }
                case SniWire.PROPERTIES + ".GetAll" -> {
                    String of = b.readString(m);
                    reply(b, m, out -> {
                        if (of.equals(SniWire.MENU_INTERFACE) || of.isEmpty()) {
                            SniWire.menuProperties(out);
                        } else {
                            out.open('a', "{sv}");
                            out.close();
                        }
                    });
                }
                case SniWire.INTROSPECTABLE + ".Introspect" -> reply(b, m, out -> out.string(SniWire.MENU_XML));
                case SniWire.MENU_INTERFACE + ".GetLayout" -> {
                    int parent = b.readInt(m, 'i');
                    int rev = revision;
                    reply(b, m, out -> SniWire.layout(out, rev, menu, parent));
                }
                case SniWire.MENU_INTERFACE + ".GetGroupProperties" -> {
                    int[] ids = b.readInts(m);
                    reply(b, m, out -> SniWire.groupProperties(out, menu, ids));
                }
                case SniWire.MENU_INTERFACE + ".GetProperty" -> {
                    int id = b.readInt(m, 'i');
                    String name = b.readString(m);
                    MemorySegment reply = b.newMethodReturn(m);
                    SdBus.Out out = b.out(reply);
                    try {
                        if (!SniWire.itemPropertyOf(out, menu, id, name)) {
                            b.unref(reply);
                            return b.fail(error, "org.freedesktop.DBus.Error.InvalidArgs", "No property " + name);
                        }
                    } finally {
                        out.release();
                    }
                    b.sendAndUnref(reply);
                }
                case SniWire.MENU_INTERFACE + ".Event" -> {
                    int id = b.readInt(m, 'i');
                    String event = b.readString(m);
                    reply(b, m, out -> {});
                    clicked(menu, id, event);
                }
                case SniWire.MENU_INTERFACE + ".EventGroup" -> {
                    List<int[]> clicks = new ArrayList<>();
                    List<String> names = new ArrayList<>();
                    b.enter(m, 'a', "(isvu)");
                    while (b.enter(m, 'r', "isvu")) {
                        clicks.add(new int[] {b.readInt(m, 'i')});
                        names.add(b.readString(m));
                        b.skip(m, "vu");
                        b.exit(m);
                    }
                    b.exit(m);
                    reply(b, m, out -> {
                        out.open('a', "i");
                        out.close();
                    });
                    for (int i = 0; i < clicks.size(); i++) {
                        clicked(menu, clicks.get(i)[0], names.get(i));
                    }
                }
                case SniWire.MENU_INTERFACE + ".AboutToShow" -> reply(b, m, out -> out.bool(false));
                case SniWire.MENU_INTERFACE + ".AboutToShowGroup" ->
                    reply(b, m, out -> {
                        out.open('a', "i");
                        out.close();
                        out.open('a', "i");
                        out.close();
                    });
                default -> {
                    return 0;
                }
            }
            return 1;
        } catch (Throwable t) {
            LOG.log(Level.FINE, "Tray menu call failed", t);
            return b.fail(error, "org.freedesktop.DBus.Error.Failed", String.valueOf(t.getMessage()));
        }
    }

    /** A menu event: a click on an item that can be chosen tells the owner. */
    private void clicked(List<TrayView.Item> menu, int id, String event) {
        if (!"clicked".equals(event)) {
            return;
        }
        int index = SniWire.indexOf(menu, id);
        if (index >= 0 && menu.get(index).enabled() && !menu.get(index).separator()) {
            events.chosen(id);
        }
    }

    /** The watcher came or went: register again when it came back, say so when it went. Never throws. */
    @SuppressWarnings("unused") // an upcall
    private int onOwnerChanged(MemorySegment m, MemorySegment userdata, MemorySegment error) {
        SdBus b = bus;
        if (b == null) {
            return 0;
        }
        try {
            String name = b.readString(m);
            b.readString(m); // the old owner
            String owner = b.readString(m);
            if (!SniWire.WATCHER.equals(name)) {
                return 0;
            }
            if (owner.isEmpty()) {
                events.availability(false, "the StatusNotifierWatcher left the session bus");
            } else {
                register();
            }
        } catch (Throwable t) {
            LOG.log(Level.FINE, "Tray watcher change not handled", t);
        }
        return 0;
    }

    /** The watcher's answer to the registration. Never throws. */
    @SuppressWarnings("unused") // an upcall
    private int onRegistered(MemorySegment m, MemorySegment userdata, MemorySegment error) {
        SdBus b = bus;
        if (b == null) {
            return 0;
        }
        try {
            String failure = b.errorOf(m);
            if (failure == null) {
                events.availability(true, "");
            } else {
                events.availability(false, "the StatusNotifierWatcher refused the item: " + failure);
            }
        } catch (Throwable t) {
            LOG.log(Level.FINE, "Tray registration reply not read", t);
        }
        return 1;
    }

    /** What a reply's body is written by. */
    @FunctionalInterface
    private interface Body {
        void write(BusOut out) throws IOException;
    }

    private static void reply(SdBus b, MemorySegment call, Body body) throws IOException {
        MemorySegment reply = b.newMethodReturn(call);
        SdBus.Out out = b.out(reply);
        try {
            body.write(out);
        } catch (IOException | RuntimeException e) {
            b.unref(reply);
            throw e;
        } finally {
            out.release();
        }
        b.sendAndUnref(reply);
    }

    /** libc's calls the bus thread waits with. */
    private static final class Libc {

        /** {@code struct pollfd}: fd, events, revents. */
        static final MemoryLayout POLLFD =
                MemoryLayout.structLayout(ValueLayout.JAVA_INT, ValueLayout.JAVA_SHORT, ValueLayout.JAVA_SHORT);

        private final MethodHandle poll;
        private final MethodHandle eventfd;
        private final MethodHandle read;
        private final MethodHandle write;
        private final MethodHandle close;
        private final MethodHandle clockGettime;

        private Libc(MethodHandle[] h) {
            poll = h[0];
            eventfd = h[1];
            read = h[2];
            write = h[3];
            close = h[4];
            clockGettime = h[5];
        }

        static Libc bind() throws IOException {
            Linker linker = Linker.nativeLinker();
            var lookup = linker.defaultLookup();
            ValueLayout.OfInt i = ValueLayout.JAVA_INT;
            ValueLayout.OfLong l = ValueLayout.JAVA_LONG;
            try {
                return new Libc(new MethodHandle[] {
                    linker.downcallHandle(lookup.findOrThrow("poll"), FunctionDescriptor.of(i, SdBus.PTR, l, i)),
                    linker.downcallHandle(lookup.findOrThrow("eventfd"), FunctionDescriptor.of(i, i, i)),
                    linker.downcallHandle(lookup.findOrThrow("read"), FunctionDescriptor.of(l, i, SdBus.PTR, l)),
                    linker.downcallHandle(lookup.findOrThrow("write"), FunctionDescriptor.of(l, i, SdBus.PTR, l)),
                    linker.downcallHandle(lookup.findOrThrow("close"), FunctionDescriptor.of(i, i)),
                    linker.downcallHandle(lookup.findOrThrow("clock_gettime"), FunctionDescriptor.of(i, i, SdBus.PTR)),
                });
            } catch (RuntimeException e) {
                throw new IOException("libc's poll and eventfd cannot be bound", e);
            }
        }

        int eventfd() throws IOException {
            try {
                int fd = (int) eventfd.invokeExact(0, EFD_CLOEXEC | EFD_NONBLOCK);
                if (fd < 0) {
                    throw new IOException("eventfd failed");
                }
                return fd;
            } catch (IOException e) {
                throw e;
            } catch (Throwable t) {
                throw new IOException("eventfd failed", t);
            }
        }

        /** Adds one to eventfd {@code fd}, which wakes a {@link #poll} on it. Any thread. */
        void signal(int fd) {
            try (Arena arena = Arena.ofConfined()) {
                long ignored = (long) write.invokeExact(fd, arena.allocateFrom(ValueLayout.JAVA_LONG, 1L), 8L);
            } catch (Throwable t) {
                // The fd was closed by a tray ending: nothing to wake.
            }
        }

        /** Reads eventfd {@code fd} back to 0. */
        void drain(int fd) {
            try (Arena arena = Arena.ofConfined()) {
                long ignored = (long) read.invokeExact(fd, arena.allocate(ValueLayout.JAVA_LONG), 8L);
            } catch (Throwable t) {
                // Nothing waits.
            }
        }

        void poll(MemorySegment fds, int timeoutMillis) {
            try {
                int ignored = (int) poll.invokeExact(fds, 2L, timeoutMillis);
            } catch (Throwable t) {
                // An EINTR or the like: the loop goes round again.
            }
        }

        void close(int fd) {
            try {
                int ignored = (int) close.invokeExact(fd);
            } catch (Throwable t) {
                // Nothing to do.
            }
        }

        /** {@code CLOCK_MONOTONIC} in microseconds, the clock sd-bus's timeouts are on. */
        long monotonicMicros() {
            try (Arena arena = Arena.ofConfined()) {
                MemorySegment ts = arena.allocate(16);
                int ignored = (int) clockGettime.invokeExact(CLOCK_MONOTONIC, ts);
                return ts.get(ValueLayout.JAVA_LONG, 0) * 1_000_000L + ts.get(ValueLayout.JAVA_LONG, 8) / 1000L;
            } catch (Throwable t) {
                return 0;
            }
        }
    }
}
