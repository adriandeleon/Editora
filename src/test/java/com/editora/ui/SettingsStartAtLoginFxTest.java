package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;

import com.editora.base.Os;
import com.editora.testkit.Await;
import com.editora.tray.Autostart;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Settings ▸ AI Agent ▸ ADE sessions ▸ "Start the ADE when you log in" (docs/ade-tray.md; Pauta TRAY-06, TRAY-07), on a
 * Linux home folder of the test's own: the switch shows the entry as it is, turning it on writes the entry with
 * {@code --ade --minimized}, "Start it behind the tray icon" writes it again without {@code --minimized}, an entry
 * turned off by the desktop shows off, and a run from source says it has nothing to start.
 */
@Tag("fx")
class SettingsStartAtLoginFxTest {

    private static final String LAUNCHER = "/opt/editora/bin/Editora";

    @TempDir
    Path home;

    private @Nullable SettingsRig rig;
    private final Supplier<Autostart> before = SettingsAiPages.autostart;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        SettingsAiPages.autostart = before;
        SettingsRig r = rig;
        if (r != null) {
            r.close();
        }
    }

    private SettingsRig open(Optional<String> launcher) throws Exception {
        SettingsAiPages.autostart = () -> new Autostart(Os.Kind.LINUX, launcher, home, Map.of(), argv -> {
            throw new AssertionError("no command on Linux: " + argv);
        });
        SettingsRig r = SettingsRig.create();
        rig = r;
        FxTestSupport.runOnFx(r::show);
        return r;
    }

    private static <T> T pagesField(SettingsRig r, String name) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            SettingsAiPages pages = FxTestSupport.field(r.window, "aiPages");
            return FxTestSupport.field(pages, name);
        });
    }

    private static boolean onFx(java.util.concurrent.Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    @Test
    void theSwitchWritesTheEntryAndShowsWhatTheDesktopDid() throws Exception {
        SettingsRig r = open(Optional.of(LAUNCHER));
        CheckBox login = pagesField(r, "loginCheck");
        Path entry = home.resolve(".config/autostart/editora-ade.desktop");
        Await.until(() -> onFx(() -> !login.isDisabled()), "the entry was read");
        FxTestSupport.runOnFx(() -> assertFalse(login.isSelected(), "no entry: off"));

        FxTestSupport.runOnFx(() -> login.setSelected(true));
        Await.until(() -> Files.isRegularFile(entry), "turning it on writes the entry");
        assertTrue(read(entry).contains("Exec=\"" + LAUNCHER + "\" --ade --minimized\n"), "behind the icon by default");

        // "Start it behind the tray icon" off: the entry is written again without --minimized.
        Await.until(() -> onFx(() -> !login.isDisabled()), "the change was answered");
        FxTestSupport.runOnFx(() -> ((CheckBox) r.window.settingControls.get("adeStartInTray")).setSelected(false));
        Await.until(() -> !read(entry).contains("--minimized"), "the entry follows the setting");
        assertFalse(r.settings.isAdeStartInTray());

        // Turned off in the desktop's own startup list: shown off when Settings is shown again.
        Files.writeString(entry, read(entry) + "Hidden=true\n", StandardCharsets.UTF_8);
        FxTestSupport.runOnFx(r.window::syncAll);
        Await.until(() -> onFx(() -> !login.isSelected()), "an entry the desktop turned off shows off");

        FxTestSupport.runOnFx(() -> login.setSelected(true));
        Await.until(() -> !read(entry).contains("Hidden=true"), "turning it on here turns it on again");
        FxTestSupport.runOnFx(() -> login.setSelected(false));
        Await.until(() -> !Files.exists(entry), "turning it off removes the entry");
    }

    @Test
    void aRunFromSourceSaysItHasNothingToStart() throws Exception {
        SettingsRig r = open(Optional.empty());
        CheckBox login = pagesField(r, "loginCheck");
        Label note = pagesField(r, "loginNote");
        Await.until(() -> onFx(() -> note.isVisible()), "the entry was read");
        FxTestSupport.runOnFx(() -> {
            assertEquals(tr("settings.adeStartAtLogin.notInstalled"), note.getText());
            assertTrue(login.isDisabled());
            assertFalse(login.isSelected());
        });
        assertFalse(Files.exists(home.resolve(".config")), "nothing written");
    }

    private static String read(Path file) {
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            return "";
        }
    }
}
