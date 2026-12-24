package com.editora.tray;

import java.lang.foreign.MemoryLayout;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import com.editora.testkit.Await;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Windows tray ({@link WindowsNotifyIcon}): its structures laid out as Windows reads them on x64 and arm64, its
 * text cut to the room Windows gives it, and, on Windows, an icon added, changed, given a balloon and taken away.
 */
class WindowsNotifyIconTest {

    @Test
    void notifyIconDataIsLaidOutAsShellApiDeclaresIt() {
        assertEquals(976, WindowsNotifyIcon.NOTIFYICONDATA.byteSize());
        assertEquals(8, WindowsNotifyIcon.offset("hWnd"));
        assertEquals(16, WindowsNotifyIcon.offset("uID"));
        assertEquals(20, WindowsNotifyIcon.offset("uFlags"));
        assertEquals(24, WindowsNotifyIcon.offset("uCallbackMessage"));
        assertEquals(32, WindowsNotifyIcon.offset("hIcon"));
        assertEquals(40, WindowsNotifyIcon.offset("szTip"));
        assertEquals(296, WindowsNotifyIcon.offset("dwState"));
        assertEquals(304, WindowsNotifyIcon.offset("szInfo"));
        assertEquals(816, WindowsNotifyIcon.offset("uVersion"));
        assertEquals(820, WindowsNotifyIcon.offset("szInfoTitle"));
        assertEquals(948, WindowsNotifyIcon.offset("dwInfoFlags"));
        assertEquals(952, WindowsNotifyIcon.offset("guidItem"));
        assertEquals(968, WindowsNotifyIcon.offset("hBalloonIcon"));
    }

    @Test
    void theWindowClassAndIconInfoAreTheirWindowsSizes() {
        assertEquals(80, WindowsNotifyIcon.WNDCLASSEX.byteSize());
        assertEquals(
                64, WindowsNotifyIcon.WNDCLASSEX.byteOffset(MemoryLayout.PathElement.groupElement("lpszClassName")));
        assertEquals(32, WindowsNotifyIcon.ICONINFO.byteSize());
        assertEquals(16, WindowsNotifyIcon.ICONINFO.byteOffset(MemoryLayout.PathElement.groupElement("hbmMask")));
    }

    @Test
    void textIsCutToItsRoomNeverInsideAPair() {
        assertEquals("short", WindowsNotifyIcon.fit("short", 127));
        String longer = "x".repeat(200);
        assertEquals(127, WindowsNotifyIcon.fit(longer, 127).length());
        assertTrue(WindowsNotifyIcon.fit(longer, 127).endsWith("…"));
        String pair = "x".repeat(125) + "😀" + "tail"; // the pair at 125–126
        String fitted = WindowsNotifyIcon.fit(pair, 127);
        assertTrue(fitted.length() <= 127);
        assertTrue(!Character.isHighSurrogate(fitted.charAt(fitted.length() - 2)), fitted);
    }

    @Test
    void anAmpersandInALabelIsNoMnemonic() {
        assertEquals("Fix && ship", WindowsNotifyIcon.label("Fix & ship"));
    }

    /** On Windows: the icon is added, shown with a view, given a balloon, and removed, its thread ended. */
    @Test
    @EnabledOnOs(OS.WINDOWS)
    void onWindowsTheIconComesAndGoes() throws Exception {
        CountDownLatch said = new CountDownLatch(1);
        AtomicReference<Boolean> shown = new AtomicReference<>();
        WindowsNotifyIcon tray = WindowsNotifyIcon.start(new Tray.Events() {
            @Override
            public void activated() {}

            @Override
            public void chosen(int id) {}

            @Override
            public void availability(boolean available, String reason) {
                shown.compareAndSet(null, available);
                said.countDown();
            }
        });
        try {
            assertTrue(said.await(20, TimeUnit.SECONDS), "the shell said whether it took the icon");
            assertNotNull(shown.get());
            tray.show(new TrayView(
                    TrayView.State.WAITING,
                    2,
                    "Editora ADE · 2 sessions wait on you",
                    List.of(TrayView.Item.action(1, "Show ADE"), TrayView.Item.action(2, "Quit Editora"))));
        } finally {
            tray.dispose();
        }
        Await.until(tray::ended, "the tray's thread ends with its window");
    }
}
