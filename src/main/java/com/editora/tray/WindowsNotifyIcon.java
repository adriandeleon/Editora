package com.editora.tray;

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
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.jspecify.annotations.Nullable;

/**
 * The Windows tray: a notification-area icon ({@code Shell_NotifyIconW}, version 4) on a hidden window of its own,
 * whose window procedure is an upcall, with its own message loop on a daemon thread, {@value #THREAD}. A left click
 * (or Enter on the icon) shows the ADE, a right click its menu ({@code TrackPopupMenuEx}). Notifications stay
 * {@code DesktopNotifier}'s PowerShell toast (Pauta TRAY-09), never the icon's balloon. When Explorer restarts it sends
 * {@code TaskbarCreated}, and the icon is added again.
 *
 * <p>Calls from the FX thread are queued and posted to the window ({@link #WM_WAKE}), so they never wait on the shell.
 */
public final class WindowsNotifyIcon implements Tray {

    private static final Logger LOG = Logger.getLogger(WindowsNotifyIcon.class.getName());

    static final String THREAD = "editora-tray";

    static final int WM_DESTROY = 0x0002;
    static final int WM_NULL = 0x0000;
    static final int WM_CONTEXTMENU = 0x007B;
    static final int WM_APP = 0x8000;
    /** The icon's messages to its window. */
    static final int WM_TRAY = WM_APP + 1;
    /** A queued task waits. */
    static final int WM_WAKE = WM_APP + 2;

    static final int NIM_ADD = 0;
    static final int NIM_MODIFY = 1;
    static final int NIM_DELETE = 2;
    static final int NIM_SETVERSION = 4;
    static final int NIF_MESSAGE = 0x1;
    static final int NIF_ICON = 0x2;
    static final int NIF_TIP = 0x4;
    static final int NIF_SHOWTIP = 0x80;
    static final int NOTIFYICON_VERSION_4 = 4;
    static final int NIN_SELECT = 0x400;
    static final int NIN_KEYSELECT = 0x401;

    static final int MF_STRING = 0x0;
    static final int MF_GRAYED = 0x1;
    static final int MF_SEPARATOR = 0x800;
    static final int TPM_RIGHTBUTTON = 0x2;
    static final int TPM_NONOTIFY = 0x80;
    static final int TPM_RETURNCMD = 0x100;
    static final int SM_CXSMICON = 49;
    static final int WS_POPUP = 0x80000000;
    static final int WS_EX_TOOLWINDOW = 0x80;

    /** The tooltip's, the (unused) balloon text's and its title's room, in UTF-16 units with the terminating NUL. */
    static final int TIP_CHARS = 128;

    static final int INFO_CHARS = 256;
    static final int INFO_TITLE_CHARS = 64;

    /** {@code NOTIFYICONDATAW} as on x64 and arm64: 976 bytes. */
    static final StructLayout NOTIFYICONDATA = MemoryLayout.structLayout(
            ValueLayout.JAVA_INT.withName("cbSize"),
            MemoryLayout.paddingLayout(4),
            ValueLayout.ADDRESS.withName("hWnd"),
            ValueLayout.JAVA_INT.withName("uID"),
            ValueLayout.JAVA_INT.withName("uFlags"),
            ValueLayout.JAVA_INT.withName("uCallbackMessage"),
            MemoryLayout.paddingLayout(4),
            ValueLayout.ADDRESS.withName("hIcon"),
            MemoryLayout.sequenceLayout(TIP_CHARS, ValueLayout.JAVA_CHAR).withName("szTip"),
            ValueLayout.JAVA_INT.withName("dwState"),
            ValueLayout.JAVA_INT.withName("dwStateMask"),
            MemoryLayout.sequenceLayout(INFO_CHARS, ValueLayout.JAVA_CHAR).withName("szInfo"),
            ValueLayout.JAVA_INT.withName("uVersion"),
            MemoryLayout.sequenceLayout(INFO_TITLE_CHARS, ValueLayout.JAVA_CHAR).withName("szInfoTitle"),
            ValueLayout.JAVA_INT.withName("dwInfoFlags"),
            MemoryLayout.sequenceLayout(16, ValueLayout.JAVA_BYTE).withName("guidItem"),
            ValueLayout.ADDRESS.withName("hBalloonIcon"));

    /** {@code WNDCLASSEXW}: 80 bytes. */
    static final StructLayout WNDCLASSEX = MemoryLayout.structLayout(
            ValueLayout.JAVA_INT.withName("cbSize"),
            ValueLayout.JAVA_INT.withName("style"),
            ValueLayout.ADDRESS.withName("lpfnWndProc"),
            ValueLayout.JAVA_INT.withName("cbClsExtra"),
            ValueLayout.JAVA_INT.withName("cbWndExtra"),
            ValueLayout.ADDRESS.withName("hInstance"),
            ValueLayout.ADDRESS.withName("hIcon"),
            ValueLayout.ADDRESS.withName("hCursor"),
            ValueLayout.ADDRESS.withName("hbrBackground"),
            ValueLayout.ADDRESS.withName("lpszMenuName"),
            ValueLayout.ADDRESS.withName("lpszClassName"),
            ValueLayout.ADDRESS.withName("hIconSm"));

    /** {@code ICONINFO}: 32 bytes. */
    static final StructLayout ICONINFO = MemoryLayout.structLayout(
            ValueLayout.JAVA_INT.withName("fIcon"),
            ValueLayout.JAVA_INT.withName("xHotspot"),
            ValueLayout.JAVA_INT.withName("yHotspot"),
            MemoryLayout.paddingLayout(4),
            ValueLayout.ADDRESS.withName("hbmMask"),
            ValueLayout.ADDRESS.withName("hbmColor"));

    /** {@code MSG}: 48 bytes, read by nothing here. */
    static final long MSG_SIZE = 48;

    /** {@code BITMAPINFO} with one {@code RGBQUAD}: 44 bytes. */
    static final long BITMAPINFO_SIZE = 44;

    private static final AtomicInteger INSTANCES = new AtomicInteger();

    private final Events events;
    /** user32's and the rest, bound on the tray thread (binding them costs the FX thread nothing). */
    private volatile @Nullable Win32 bound;

    private final Thread thread;
    private final String className;
    private final ConcurrentLinkedQueue<Runnable> tasks = new ConcurrentLinkedQueue<>();
    /** The window procedure's stub and the class name, alive while the window is. */
    private final Arena arena = Arena.ofShared();
    /** The hidden window, once made; posted to from any thread. */
    private volatile MemorySegment hwnd = MemorySegment.NULL;

    private volatile boolean stopping;
    /** Whether the shell shows the icon now: a notification is posted from it only then. */
    private volatile boolean shown;

    private volatile @Nullable TrayView handed;

    // The tray thread's own state.
    private int taskbarCreated;
    private MemorySegment icon = MemorySegment.NULL;
    private @Nullable TrayView view;

    private WindowsNotifyIcon(Events events) {
        this.events = events;
        this.className = "EditoraTray" + INSTANCES.incrementAndGet();
        this.thread = new Thread(this::run, THREAD);
        this.thread.setDaemon(true);
    }

    /**
     * Starts the tray on its own thread, which binds user32, shell32 and gdi32 and makes the icon. Returns at once;
     * whether the shell took the icon comes as {@link Events#availability}.
     */
    static WindowsNotifyIcon start(Events events) {
        WindowsNotifyIcon tray = new WindowsNotifyIcon(events);
        tray.thread.start();
        return tray;
    }

    /** The bound calls: on the tray thread, once {@link #run} bound them. */
    private Win32 win() {
        Win32 w = bound;
        if (w == null) {
            throw new IllegalStateException("user32 is not bound yet");
        }
        return w;
    }

    @Override
    public void show(TrayView next) {
        if (next.equals(handed)) {
            return;
        }
        handed = next;
        submit(() -> apply(next));
    }

    @Override
    public void dispose() {
        stopping = true;
        submit(this::remove);
    }

    @Override
    public String backend() {
        return "win32";
    }

    /** Whether the tray thread has ended. A test seam. */
    boolean ended() {
        return !thread.isAlive();
    }

    private void submit(Runnable task) {
        tasks.add(task);
        MemorySegment h = hwnd;
        Win32 w = bound;
        if (!h.equals(MemorySegment.NULL) && w != null) {
            w.post(h, WM_WAKE);
        }
    }

    // ---- the tray thread ----

    private void run() {
        try {
            Win32 win = Win32.bind();
            bound = win;
            MethodHandle proc = MethodHandles.lookup()
                    .findVirtual(
                            WindowsNotifyIcon.class,
                            "windowProc",
                            MethodType.methodType(long.class, MemorySegment.class, int.class, long.class, long.class))
                    .bindTo(this);
            MemorySegment stub = Linker.nativeLinker().upcallStub(proc, Win32.WNDPROC, arena);
            MemorySegment name = wide(arena, className);
            MemorySegment instance = win.moduleHandle();
            win.registerClass(arena, stub, instance, name);
            MemorySegment window = win.createWindow(name, instance);
            taskbarCreated = win.registerMessage("TaskbarCreated");
            hwnd = window;
            if (stopping) {
                remove();
            } else {
                add();
            }
            win.post(window, WM_WAKE); // a task queued before the window existed
            win.loop();
            win.unregisterClass(name, instance);
        } catch (Throwable t) {
            LOG.log(Level.INFO, "The tray icon stopped", t);
            shown = false;
            events.availability(false, t.getMessage() == null ? t.toString() : t.getMessage());
        } finally {
            hwnd = MemorySegment.NULL;
            arena.close();
        }
    }

    /** The window procedure. Never throws: an exception out of an upcall would end the JVM. */
    @SuppressWarnings("unused") // an upcall
    private long windowProc(MemorySegment window, int message, long wParam, long lParam) {
        try {
            if (message == WM_WAKE) {
                Runnable task;
                while ((task = tasks.poll()) != null) {
                    task.run();
                }
                return 0;
            }
            if (message == WM_TRAY) {
                int event = (int) (lParam & 0xFFFF);
                switch (event) {
                    case NIN_SELECT, NIN_KEYSELECT -> events.activated();
                    case WM_CONTEXTMENU -> menu(window, (short) (wParam & 0xFFFF), (short) ((wParam >> 16) & 0xFFFF));
                    default -> {}
                }
                return 0;
            }
            if (message == taskbarCreated && taskbarCreated != 0) {
                add(); // Explorer restarted: the icon it had is gone
                return 0;
            }
            if (message == WM_DESTROY) {
                win().postQuit();
                return 0;
            }
        } catch (Throwable t) {
            LOG.log(Level.FINE, "Tray window message not handled", t);
            return 0;
        }
        return win().defWindowProc(window, message, wParam, lParam);
    }

    /** Adds the icon (again), in the view last shown. */
    private void add() {
        try (Arena call = Arena.ofConfined()) {
            TrayView v = view;
            if (icon.equals(MemorySegment.NULL)) {
                icon = makeIcon(v == null ? TrayView.State.IDLE : v.state(), v == null ? 0 : v.waiting());
            }
            MemorySegment data = data(call, NIF_MESSAGE | NIF_ICON | NIF_TIP | NIF_SHOWTIP);
            data.set(ValueLayout.JAVA_INT, offset("uCallbackMessage"), WM_TRAY);
            data.set(ValueLayout.ADDRESS, offset("hIcon"), icon);
            text(data, "szTip", TIP_CHARS, v == null ? "Editora" : v.tooltip());
            if (!win().notifyIcon(NIM_ADD, data)) {
                shown = false;
                events.availability(false, "the notification area refused the icon (Shell_NotifyIconW)");
                return;
            }
            data.set(ValueLayout.JAVA_INT, offset("uVersion"), NOTIFYICON_VERSION_4);
            win().notifyIcon(NIM_SETVERSION, data);
            shown = true;
            events.availability(true, "");
        }
    }

    private void apply(TrayView next) {
        TrayView before = view;
        view = next;
        if (!shown) {
            return;
        }
        try (Arena call = Arena.ofConfined()) {
            int flags = NIF_TIP | NIF_SHOWTIP;
            MemorySegment old = MemorySegment.NULL;
            if (before == null || before.state() != next.state() || before.waiting() != next.waiting()) {
                old = icon;
                icon = makeIcon(next.state(), next.waiting());
                flags |= NIF_ICON;
            }
            MemorySegment data = data(call, flags);
            data.set(ValueLayout.ADDRESS, offset("hIcon"), icon);
            text(data, "szTip", TIP_CHARS, next.tooltip());
            win().notifyIcon(NIM_MODIFY, data);
            if (!old.equals(MemorySegment.NULL)) {
                win().destroyIcon(old);
            }
        }
    }

    private void menu(MemorySegment window, int x, int y) {
        TrayView v = view;
        if (v == null || v.items().isEmpty()) {
            return;
        }
        int chosen = win().popup(window, v.items(), x, y);
        if (chosen > 0) {
            events.chosen(chosen);
        }
    }

    private void remove() {
        shown = false;
        try (Arena call = Arena.ofConfined()) {
            win().notifyIcon(NIM_DELETE, data(call, 0));
        }
        if (!icon.equals(MemorySegment.NULL)) {
            win().destroyIcon(icon);
            icon = MemorySegment.NULL;
        }
        win().destroyWindow(hwnd);
    }

    private MemorySegment data(Arena call, int flags) {
        MemorySegment data = call.allocate(NOTIFYICONDATA);
        data.set(ValueLayout.JAVA_INT, 0, (int) NOTIFYICONDATA.byteSize());
        data.set(ValueLayout.ADDRESS, offset("hWnd"), hwnd);
        data.set(ValueLayout.JAVA_INT, offset("uID"), 1);
        data.set(ValueLayout.JAVA_INT, offset("uFlags"), flags);
        return data;
    }

    private MemorySegment makeIcon(TrayView.State state, int waiting) {
        int size = Math.max(16, win().systemMetric(SM_CXSMICON));
        return win().icon(TrayImages.argb(state, waiting, size), size);
    }

    /** The byte offset of field {@code name} of {@code NOTIFYICONDATAW}. */
    static long offset(String name) {
        return NOTIFYICONDATA.byteOffset(MemoryLayout.PathElement.groupElement(name));
    }

    /** Writes {@code value}, cut to fit, into the {@code chars}-unit field {@code name}, NUL-terminated. */
    private static void text(MemorySegment data, String name, int chars, String value) {
        String fitted = fit(value, chars - 1);
        long at = offset(name);
        for (int i = 0; i < fitted.length(); i++) {
            data.set(ValueLayout.JAVA_CHAR_UNALIGNED, at + 2L * i, fitted.charAt(i));
        }
        data.set(ValueLayout.JAVA_CHAR_UNALIGNED, at + 2L * fitted.length(), '\0');
    }

    /**
     * {@code text} in at most {@code max} UTF-16 units, cut with an ellipsis where it is longer and never between the
     * halves of a surrogate pair. Pure.
     */
    static String fit(String text, int max) {
        if (text.length() <= max) {
            return text;
        }
        int end = max - 1;
        if (end > 0 && Character.isHighSurrogate(text.charAt(end - 1))) {
            end--;
        }
        return text.substring(0, end) + "…";
    }

    /** A menu label as Windows reads it: an ampersand marks a mnemonic, so a title's own is doubled. Pure. */
    static String label(String text) {
        return text.replace("&", "&&");
    }

    /** {@code text} as a NUL-terminated UTF-16 string. */
    static MemorySegment wide(Arena arena, String text) {
        return arena.allocateFrom(text, StandardCharsets.UTF_16LE);
    }

    /** user32's, shell32's, gdi32's and kernel32's calls. */
    private static final class Win32 {

        static final FunctionDescriptor WNDPROC = FunctionDescriptor.of(
                ValueLayout.JAVA_LONG,
                ValueLayout.ADDRESS,
                ValueLayout.JAVA_INT,
                ValueLayout.JAVA_LONG,
                ValueLayout.JAVA_LONG);

        private static final ValueLayout P = ValueLayout.ADDRESS;
        private static final ValueLayout I = ValueLayout.JAVA_INT;
        private static final ValueLayout L = ValueLayout.JAVA_LONG;

        private final MethodHandle registerClassEx;
        private final MethodHandle unregisterClass;
        private final MethodHandle createWindowEx;
        private final MethodHandle destroyWindow;
        private final MethodHandle defWindowProc;
        private final MethodHandle getMessage;
        private final MethodHandle translateMessage;
        private final MethodHandle dispatchMessage;
        private final MethodHandle postMessage;
        private final MethodHandle postQuitMessage;
        private final MethodHandle registerWindowMessage;
        private final MethodHandle createPopupMenu;
        private final MethodHandle appendMenu;
        private final MethodHandle trackPopupMenuEx;
        private final MethodHandle destroyMenu;
        private final MethodHandle setForegroundWindow;
        private final MethodHandle getSystemMetrics;
        private final MethodHandle createIconIndirect;
        private final MethodHandle destroyIcon;
        private final MethodHandle shellNotifyIcon;
        private final MethodHandle createDibSection;
        private final MethodHandle createBitmap;
        private final MethodHandle deleteObject;
        private final MethodHandle getModuleHandle;

        private Win32(SymbolLookup user32, SymbolLookup shell32, SymbolLookup gdi32, SymbolLookup kernel32) {
            Linker linker = Linker.nativeLinker();
            registerClassEx = h(linker, user32, "RegisterClassExW", FunctionDescriptor.of(ValueLayout.JAVA_SHORT, P));
            unregisterClass = h(linker, user32, "UnregisterClassW", FunctionDescriptor.of(I, P, P));
            createWindowEx =
                    h(linker, user32, "CreateWindowExW", FunctionDescriptor.of(P, I, P, P, I, I, I, I, I, P, P, P, P));
            destroyWindow = h(linker, user32, "DestroyWindow", FunctionDescriptor.of(I, P));
            defWindowProc = h(linker, user32, "DefWindowProcW", FunctionDescriptor.of(L, P, I, L, L));
            getMessage = h(linker, user32, "GetMessageW", FunctionDescriptor.of(I, P, P, I, I));
            translateMessage = h(linker, user32, "TranslateMessage", FunctionDescriptor.of(I, P));
            dispatchMessage = h(linker, user32, "DispatchMessageW", FunctionDescriptor.of(L, P));
            postMessage = h(linker, user32, "PostMessageW", FunctionDescriptor.of(I, P, I, L, L));
            postQuitMessage = h(linker, user32, "PostQuitMessage", FunctionDescriptor.ofVoid(I));
            registerWindowMessage = h(linker, user32, "RegisterWindowMessageW", FunctionDescriptor.of(I, P));
            createPopupMenu = h(linker, user32, "CreatePopupMenu", FunctionDescriptor.of(P));
            appendMenu = h(linker, user32, "AppendMenuW", FunctionDescriptor.of(I, P, I, L, P));
            trackPopupMenuEx = h(linker, user32, "TrackPopupMenuEx", FunctionDescriptor.of(I, P, I, I, I, P, P));
            destroyMenu = h(linker, user32, "DestroyMenu", FunctionDescriptor.of(I, P));
            setForegroundWindow = h(linker, user32, "SetForegroundWindow", FunctionDescriptor.of(I, P));
            getSystemMetrics = h(linker, user32, "GetSystemMetrics", FunctionDescriptor.of(I, I));
            createIconIndirect = h(linker, user32, "CreateIconIndirect", FunctionDescriptor.of(P, P));
            destroyIcon = h(linker, user32, "DestroyIcon", FunctionDescriptor.of(I, P));
            shellNotifyIcon = h(linker, shell32, "Shell_NotifyIconW", FunctionDescriptor.of(I, I, P));
            createDibSection = h(linker, gdi32, "CreateDIBSection", FunctionDescriptor.of(P, P, P, I, P, P, I));
            createBitmap = h(linker, gdi32, "CreateBitmap", FunctionDescriptor.of(P, I, I, I, I, P));
            deleteObject = h(linker, gdi32, "DeleteObject", FunctionDescriptor.of(I, P));
            getModuleHandle = h(linker, kernel32, "GetModuleHandleW", FunctionDescriptor.of(P, P));
        }

        static Win32 bind() throws IOException {
            try {
                return new Win32(
                        SymbolLookup.libraryLookup("user32", Arena.global()),
                        SymbolLookup.libraryLookup("shell32", Arena.global()),
                        SymbolLookup.libraryLookup("gdi32", Arena.global()),
                        SymbolLookup.libraryLookup("kernel32", Arena.global()));
            } catch (RuntimeException e) {
                throw new IOException("user32, shell32 or gdi32 cannot be bound", e);
            }
        }

        private static MethodHandle h(Linker linker, SymbolLookup lib, String name, FunctionDescriptor d) {
            return linker.downcallHandle(lib.findOrThrow(name), d);
        }

        MemorySegment moduleHandle() throws Throwable {
            return (MemorySegment) getModuleHandle.invokeExact(MemorySegment.NULL);
        }

        void registerClass(Arena arena, MemorySegment proc, MemorySegment instance, MemorySegment name)
                throws Throwable {
            MemorySegment wc = arena.allocate(WNDCLASSEX);
            wc.set(ValueLayout.JAVA_INT, 0, (int) WNDCLASSEX.byteSize());
            wc.set(ValueLayout.ADDRESS, field(WNDCLASSEX, "lpfnWndProc"), proc);
            wc.set(ValueLayout.ADDRESS, field(WNDCLASSEX, "hInstance"), instance);
            wc.set(ValueLayout.ADDRESS, field(WNDCLASSEX, "lpszClassName"), name);
            if ((short) registerClassEx.invokeExact(wc) == 0) {
                throw new IOException("RegisterClassExW failed");
            }
        }

        void unregisterClass(MemorySegment name, MemorySegment instance) {
            try {
                int ignored = (int) unregisterClass.invokeExact(name, instance);
            } catch (Throwable t) {
                // The class goes with the process.
            }
        }

        MemorySegment createWindow(MemorySegment className, MemorySegment instance) throws Throwable {
            MemorySegment window = (MemorySegment) createWindowEx.invokeExact(
                    WS_EX_TOOLWINDOW,
                    className,
                    className,
                    WS_POPUP,
                    0,
                    0,
                    0,
                    0,
                    MemorySegment.NULL,
                    MemorySegment.NULL,
                    instance,
                    MemorySegment.NULL);
            if (window.equals(MemorySegment.NULL)) {
                throw new IOException("CreateWindowExW failed");
            }
            return window;
        }

        void destroyWindow(MemorySegment window) {
            try {
                int ignored = (int) destroyWindow.invokeExact(window);
            } catch (Throwable t) {
                // Nothing to do.
            }
        }

        long defWindowProc(MemorySegment window, int message, long wParam, long lParam) {
            try {
                return (long) defWindowProc.invokeExact(window, message, wParam, lParam);
            } catch (Throwable t) {
                return 0;
            }
        }

        /** Runs the thread's message loop until {@code WM_QUIT}. */
        void loop() throws Throwable {
            try (Arena arena = Arena.ofConfined()) {
                MemorySegment msg = arena.allocate(MSG_SIZE, 8);
                while ((int) getMessage.invokeExact(msg, MemorySegment.NULL, 0, 0) > 0) {
                    int ignored = (int) translateMessage.invokeExact(msg);
                    long ignoredToo = (long) dispatchMessage.invokeExact(msg);
                }
            }
        }

        void post(MemorySegment window, int message) {
            try {
                int ignored = (int) postMessage.invokeExact(window, message, 0L, 0L);
            } catch (Throwable t) {
                // The window has gone.
            }
        }

        void postQuit() throws Throwable {
            postQuitMessage.invokeExact(0);
        }

        int registerMessage(String name) throws Throwable {
            try (Arena arena = Arena.ofConfined()) {
                return (int) registerWindowMessage.invokeExact(wide(arena, name));
            }
        }

        int systemMetric(int index) {
            try {
                return (int) getSystemMetrics.invokeExact(index);
            } catch (Throwable t) {
                return 16;
            }
        }

        boolean notifyIcon(int message, MemorySegment data) {
            try {
                return (int) shellNotifyIcon.invokeExact(message, data) != 0;
            } catch (Throwable t) {
                return false;
            }
        }

        /** Shows {@code items} as a popup menu at screen point (x, y) and returns the id chosen, or 0. */
        int popup(MemorySegment window, List<TrayView.Item> items, int x, int y) {
            try (Arena arena = Arena.ofConfined()) {
                MemorySegment menu = (MemorySegment) createPopupMenu.invokeExact();
                if (menu.equals(MemorySegment.NULL)) {
                    return 0;
                }
                try {
                    for (TrayView.Item item : items) {
                        boolean separator = item.separator();
                        int flags = separator ? MF_SEPARATOR : MF_STRING | (item.enabled() ? 0 : MF_GRAYED);
                        MemorySegment text = separator ? MemorySegment.NULL : wide(arena, label(item.label()));
                        int ignored =
                                (int) appendMenu.invokeExact(menu, flags, separator ? 0L : (long) item.id(), text);
                    }
                    // The menu closes when the user clicks elsewhere only if its window is in front.
                    int foreground = (int) setForegroundWindow.invokeExact(window);
                    int chosen = (int) trackPopupMenuEx.invokeExact(
                            menu, TPM_RETURNCMD | TPM_NONOTIFY | TPM_RIGHTBUTTON, x, y, window, MemorySegment.NULL);
                    int ignoredToo = (int) postMessage.invokeExact(window, WM_NULL, 0L, 0L);
                    return chosen;
                } finally {
                    int ignored = (int) destroyMenu.invokeExact(menu);
                }
            } catch (Throwable t) {
                LOG.log(Level.FINE, "Tray menu not shown", t);
                return 0;
            }
        }

        /** An icon of {@code argb} pixels, {@code size} square: a 32-bit top-down DIB with its alpha. */
        MemorySegment icon(int[] argb, int size) {
            try (Arena arena = Arena.ofConfined()) {
                MemorySegment info = arena.allocate(BITMAPINFO_SIZE, 4);
                info.set(ValueLayout.JAVA_INT, 0, 40); // biSize
                info.set(ValueLayout.JAVA_INT, 4, size); // biWidth
                info.set(ValueLayout.JAVA_INT, 8, -size); // biHeight: negative, top-down
                info.set(ValueLayout.JAVA_SHORT, 12, (short) 1); // biPlanes
                info.set(ValueLayout.JAVA_SHORT, 14, (short) 32); // biBitCount; biCompression 0 = BI_RGB
                MemorySegment bits = arena.allocate(ValueLayout.ADDRESS);
                MemorySegment color = (MemorySegment)
                        createDibSection.invokeExact(MemorySegment.NULL, info, 0, bits, MemorySegment.NULL, 0);
                if (color.equals(MemorySegment.NULL)) {
                    return MemorySegment.NULL;
                }
                MemorySegment mask = (MemorySegment) createBitmap.invokeExact(size, size, 1, 1, MemorySegment.NULL);
                try {
                    // 0xAARRGGBB stored little-endian is B, G, R, A: the DIB's own order.
                    MemorySegment pixels = bits.get(ValueLayout.ADDRESS, 0).reinterpret(4L * size * size);
                    MemorySegment.copy(argb, 0, pixels, ValueLayout.JAVA_INT_UNALIGNED, 0, argb.length);
                    MemorySegment ii = arena.allocate(ICONINFO);
                    ii.set(ValueLayout.JAVA_INT, 0, 1); // fIcon
                    ii.set(ValueLayout.ADDRESS, field(ICONINFO, "hbmMask"), mask);
                    ii.set(ValueLayout.ADDRESS, field(ICONINFO, "hbmColor"), color);
                    return (MemorySegment) createIconIndirect.invokeExact(ii);
                } finally {
                    int ignored = (int) deleteObject.invokeExact(color); // the icon keeps copies
                    int ignoredToo = (int) deleteObject.invokeExact(mask);
                }
            } catch (Throwable t) {
                LOG.log(Level.FINE, "Tray icon image not made", t);
                return MemorySegment.NULL;
            }
        }

        void destroyIcon(MemorySegment icon) {
            try {
                int ignored = (int) destroyIcon.invokeExact(icon);
            } catch (Throwable t) {
                // Nothing to do.
            }
        }

        private static long field(StructLayout layout, String name) {
            return layout.byteOffset(MemoryLayout.PathElement.groupElement(name));
        }
    }
}
