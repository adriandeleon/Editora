package com.editora.tray;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * The Linux tray ({@link LinuxStatusNotifier}) on a session bus of the test's own ({@code dbus-daemon}), never the
 * developer's: unavailable while no StatusNotifierWatcher is there, registered once a fake one comes, its properties
 * and menu read and clicked with {@code gdbus} as a panel reads them, unavailable again when the watcher leaves, and
 * its name gone after {@link LinuxStatusNotifier#dispose}.
 */
@EnabledOnOs(OS.LINUX)
class LinuxStatusNotifierTest {

    private @Nullable Process daemon;
    private @Nullable FakeWatcher watcher;
    private @Nullable LinuxStatusNotifier tray;

    private final BlockingQueue<Boolean> availability = new LinkedBlockingQueue<>();
    private final BlockingQueue<Integer> chosen = new LinkedBlockingQueue<>();
    private final AtomicInteger activated = new AtomicInteger();

    @AfterEach
    void tearDown() throws Exception {
        if (tray != null) {
            tray.dispose();
        }
        if (watcher != null) {
            watcher.stop();
        }
        if (daemon != null) {
            daemon.destroy();
            daemon.waitFor(10, TimeUnit.SECONDS);
        }
    }

    @Test
    void aPanelReadsTheItemAndItsMenuAndClicksThem() throws Exception {
        assumeTrue(onPath("dbus-daemon") && onPath("gdbus"), "dbus-daemon and gdbus are installed");
        String address = startDaemon();

        LinuxStatusNotifier item = LinuxStatusNotifier.start(events(), address);
        tray = item;
        assertEquals(Boolean.FALSE, availability.poll(30, TimeUnit.SECONDS), "no watcher yet: no tray");

        FakeWatcher fake = new FakeWatcher(address);
        watcher = fake;
        assertEquals(Boolean.TRUE, availability.poll(30, TimeUnit.SECONDS), "a watcher came: the item registered");
        assertEquals(item.busName(), fake.registered.poll(30, TimeUnit.SECONDS));

        item.show(new TrayView(
                TrayView.State.WAITING,
                2,
                "Editora ADE · 2 sessions wait on you",
                List.of(
                        TrayView.Item.note(3, "2 sessions wait on you"),
                        TrayView.Item.divider(),
                        TrayView.Item.action(100, "Fix the build"),
                        TrayView.Item.divider(),
                        TrayView.Item.action(1, "Show ADE"),
                        TrayView.Item.action(2, "Quit Editora"))));
        Await.until(
                () -> status(address, item.busName()).contains("'NeedsAttention'"),
                "the item says a session waits on you");

        String all = gdbus(
                address,
                item.busName(),
                SniWire.ITEM_PATH,
                "org.freedesktop.DBus.Properties.GetAll",
                SniWire.ITEM_INTERFACE);
        assertTrue(all.contains("'Title': <'Editora'>"), all);
        assertTrue(all.contains("'Menu': <objectpath '/MenuBar'>"), all);
        assertTrue(all.contains("'IconPixmap': <[(16, 16, [byte"), all);
        assertTrue(all.contains("'Editora ADE · 2 sessions wait on you'"), all);

        String one = gdbus(
                address,
                item.busName(),
                SniWire.ITEM_PATH,
                "org.freedesktop.DBus.Properties.Get",
                SniWire.ITEM_INTERFACE,
                "Id");
        assertTrue(one.contains("'editora'"), one);

        String layout = gdbus(
                address, item.busName(), SniWire.MENU_PATH, "com.canonical.dbusmenu.GetLayout", "0", "-1", "@as []");
        assertTrue(layout.contains("'label': <'Show ADE'>"), layout);
        assertTrue(layout.contains("'type': <'separator'>"), layout);
        assertTrue(layout.contains("'enabled': <false>"), "the status line is a note: " + layout);

        String version = gdbus(
                address,
                item.busName(),
                SniWire.MENU_PATH,
                "org.freedesktop.DBus.Properties.Get",
                SniWire.MENU_INTERFACE,
                "Version");
        assertTrue(version.contains("uint32 3"), version);

        gdbus(
                address,
                item.busName(),
                SniWire.MENU_PATH,
                "com.canonical.dbusmenu.Event",
                "100",
                "'clicked'",
                "<0>",
                "@u 0");
        assertEquals(100, chosen.poll(30, TimeUnit.SECONDS), "a click on a waiting session tells the owner");
        gdbus(
                address,
                item.busName(),
                SniWire.MENU_PATH,
                "com.canonical.dbusmenu.Event",
                "3",
                "'clicked'",
                "<0>",
                "@u 0");
        gdbus(address, item.busName(), SniWire.ITEM_PATH, "org.kde.StatusNotifierItem.Activate", "0", "0");
        Await.until(() -> activated.get() == 1, "a click on the icon activates it");
        assertTrue(chosen.isEmpty(), "the status line cannot be chosen");

        String xml = run(List.of(
                "gdbus",
                "introspect",
                "--address",
                address,
                "--dest",
                item.busName(),
                "--object-path",
                SniWire.ITEM_PATH));
        assertTrue(xml.contains("org.kde.StatusNotifierItem"), xml);

        fake.stop();
        assertEquals(Boolean.FALSE, availability.poll(30, TimeUnit.SECONDS), "the watcher left: no tray");

        item.dispose();
        Await.until(item::ended, "the bus thread ends");
        String owner = gdbus(
                address,
                "org.freedesktop.DBus",
                "/org/freedesktop/DBus",
                "org.freedesktop.DBus.NameHasOwner",
                "'" + item.busName() + "'");
        assertTrue(owner.contains("false"), "its name went with it: " + owner);
    }

    private Tray.Events events() {
        return new Tray.Events() {
            @Override
            public void activated() {
                activated.incrementAndGet();
                Await.changed();
            }

            @Override
            public void chosen(int id) {
                chosen.add(id);
            }

            @Override
            public void availability(boolean available, String reason) {
                availability.add(available);
            }
        };
    }

    private String startDaemon() throws IOException {
        Process p = new ProcessBuilder("dbus-daemon", "--session", "--nofork", "--nopidfile", "--print-address")
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
        daemon = p;
        BufferedReader out = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8));
        String address = out.readLine();
        assertNotNull(address, "dbus-daemon printed its address");
        return address.strip();
    }

    /** The item's Status property as gdbus prints it, or the failure's text (the item may not answer yet). */
    private static String status(String address, String dest) {
        try {
            return gdbus(
                    address,
                    dest,
                    SniWire.ITEM_PATH,
                    "org.freedesktop.DBus.Properties.Get",
                    SniWire.ITEM_INTERFACE,
                    "Status");
        } catch (IOException | InterruptedException | AssertionError e) {
            return String.valueOf(e.getMessage());
        }
    }

    private static String gdbus(String address, String dest, String path, String method, String... args)
            throws IOException, InterruptedException {
        List<String> command = new ArrayList<>(List.of(
                "gdbus", "call", "--address", address, "--dest", dest, "--object-path", path, "--method", method));
        command.add("--"); // so a "-1" is an argument, not an option
        command.addAll(List.of(args));
        return run(command);
    }

    private static String run(List<String> command) throws IOException, InterruptedException {
        Process p = new ProcessBuilder(command).redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(p.waitFor(30, TimeUnit.SECONDS), "gdbus finished");
        assertEquals(0, p.exitValue(), String.join(" ", command) + "\n" + out);
        return out;
    }

    private static boolean onPath(String program) {
        String path = System.getenv("PATH");
        if (path == null) {
            return false;
        }
        for (String dir : path.split(java.io.File.pathSeparator)) {
            if (!dir.isEmpty() && Files.isExecutable(Path.of(dir, program))) {
                return true;
            }
        }
        return false;
    }

    /** An {@code org.kde.StatusNotifierWatcher} that hears registrations, on a thread of its own. */
    static final class FakeWatcher {
        final BlockingQueue<String> registered = new LinkedBlockingQueue<>();
        private final Thread thread;
        private final Arena stubs = Arena.ofShared();
        private volatile boolean stopping;
        private @Nullable SdBus bus;
        private final java.util.concurrent.CountDownLatch up = new java.util.concurrent.CountDownLatch(1);
        private volatile @Nullable Throwable failed;

        FakeWatcher(String address) throws Exception {
            thread = new Thread(() -> run(address), "fake-status-notifier-watcher");
            thread.setDaemon(true);
            thread.start();
            assertTrue(up.await(30, TimeUnit.SECONDS), "the fake watcher is on the bus");
            if (failed != null) {
                throw new AssertionError("the fake watcher failed", failed);
            }
        }

        private void run(String address) {
            try {
                SdBus b = SdBus.connect(address);
                bus = b;
                MemorySegment handler = SdBus.handler(
                        MethodHandles.lookup()
                                .findVirtual(
                                        FakeWatcher.class,
                                        "handle",
                                        MethodType.methodType(
                                                int.class,
                                                MemorySegment.class,
                                                MemorySegment.class,
                                                MemorySegment.class))
                                .bindTo(this),
                        stubs);
                b.addObject(SniWire.WATCHER_PATH, handler);
                b.requestName(SniWire.WATCHER);
                up.countDown();
                while (!stopping) {
                    if (b.process() == 0) {
                        b.await(100_000); // woken by input, or after 0.1 s to see stopping
                    }
                }
                b.close();
            } catch (Throwable t) {
                failed = t;
                up.countDown();
            } finally {
                bus = null;
            }
        }

        @SuppressWarnings("unused") // an upcall
        private int handle(MemorySegment m, MemorySegment userdata, MemorySegment error) {
            SdBus b = bus;
            try {
                if (b == null || !"RegisterStatusNotifierItem".equals(b.memberOf(m))) {
                    return 0;
                }
                String service = b.readString(m);
                MemorySegment reply = b.newMethodReturn(m);
                b.sendAndUnref(reply);
                registered.add(service);
                return 1;
            } catch (Throwable t) {
                return -5;
            }
        }

        void stop() throws InterruptedException {
            stopping = true;
            thread.join(TimeUnit.SECONDS.toMillis(30));
        }
    }
}
