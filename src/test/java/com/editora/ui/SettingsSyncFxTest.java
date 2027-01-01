package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

import javafx.scene.control.Label;

import com.editora.command.CommandRegistry;
import com.editora.command.KeymapManager;
import com.editora.command.UserKeyBindings;
import com.editora.command.UserKeyBindings.Store;
import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import com.editora.git.QuietGit;
import com.editora.sync.FileSyncTarget;
import com.editora.sync.SyncCategory;
import com.editora.sync.SyncEngine;
import com.editora.sync.SyncReport;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestMethodOrder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Settings sync in a real window: what another computer pushed is usable here without a restart, what is
 * changed here reaches the other computer, and a failing sync is marked in the status bar. The other computer
 * is a plain config directory driven by the engine; the merge itself is covered by {@code SyncEngineTest}.
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SettingsSyncFxTest {

    private static final Set<SyncCategory> ALL = EnumSet.allOf(SyncCategory.class);

    private Path tmp;

    private FxWindowFixture fx;
    private SettingsSync sync;
    private Settings settings;
    private Path remote;
    private Path other;

    @BeforeAll
    void setUp() throws Exception {
        assumeTrue(QuietGit.available(), "git is not installed");
        FxTestSupport.bootToolkit();
        tmp = Files.createTempDirectory("editora-sync-fx");
        remote = tmp.resolve("remote.git");
        git(tmp, "init", "-q", "--bare", remote.toString());
        git(remote, "symbolic-ref", "HEAD", "refs/heads/main");
        other = Files.createDirectories(tmp.resolve("other"));
        fx = FxWindowFixture.create();
        settings = fx.shared.getSettings();
        sync = FxTestSupport.callOnFx(() -> fx.windowManager.settingsSync());
    }

    @AfterAll
    void tearDown() throws Exception {
        if (fx != null) {
            fx.dispose();
        }
        if (tmp != null) {
            FileSyncTarget.deleteTree(tmp);
        }
    }

    private static void git(Path dir, String... args) throws Exception {
        List<String> argv = new ArrayList<>(List.of("git"));
        argv.addAll(List.of(args));
        Process p = new ProcessBuilder(argv)
                .directory(dir.toFile())
                .redirectErrorStream(true)
                .start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(p.waitFor(30, TimeUnit.SECONDS));
        assertEquals(0, p.exitValue(), out);
    }

    private SyncReport otherSyncs() {
        QuietGit git = new QuietGit(other.resolve("sync").resolve("repo"), false);
        return new SyncEngine(git, remote.toString(), "main", new FileSyncTarget(other), "other").run(ALL, false);
    }

    private void writeOther(String path, String text) throws Exception {
        Path file = other.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text, StandardCharsets.UTF_8);
    }

    /** Runs "Sync Now" and waits for the run to end. */
    private SettingsSync.State syncNow() throws Exception {
        FxTestSupport.runOnFx(sync::syncNow);
        SettingsSync.State[] state = new SettingsSync.State[1];
        Await.until(
                () -> (state[0] = onFx(sync::state)).phase() != SettingsSync.Phase.SYNCING,
                "the sync did not finish",
                Duration.ofSeconds(60));
        FxTestSupport.drainFx();
        return state[0];
    }

    private boolean problemMarkerShown() throws Exception {
        return FxTestSupport.callOnFx(() -> {
            StatusBar bar = fx.controller.statusBar();
            Label marker = FxTestSupport.field(bar, "syncProblem");
            return marker.isVisible();
        });
    }

    @Test
    @Order(1)
    void nothingRunsUntilSyncIsConnected() throws Exception {
        assertEquals(SettingsSync.Phase.OFF, FxTestSupport.callOnFx(sync::state).phase());
        assertEquals(SettingsSync.Phase.OFF, syncNow().phase(), "Sync Now with no repository only says so");
        assertFalse(Files.exists(fx.configDir.resolve("sync")), "and creates nothing");
    }

    @Test
    @Order(2)
    void whatAnotherComputerPushedIsUsableHereWithoutARestart() throws Exception {
        writeOther("dictionary.txt", "zzqword\n");
        writeOther(
                "abbreviations.json",
                "{\"schemaVersion\":1,\"abbreviations\":[{\"abbreviation\":\"zzq\",\"expansion\":\"synced text\"}]}");
        writeOther("snippets/plaintext.json", "{ \"greet\": { \"prefix\": \"zzgreet\", \"body\": \"hello\" } }");
        writeOther("templates/zznote.json", "{\"name\":\"ZZ Note\",\"fileName\":\"note.txt\",\"body\":\"x\"}");
        assertTrue(otherSyncs().ok());

        // A buffer that is already open when the sync runs: it holds its own copy of the abbreviations.
        EditorBuffer buffer = FxTestSupport.callOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setContent("zzq");
            FxTestSupport.call(fx.controller, "addBuffer", new Class[] {EditorBuffer.class, boolean.class}, b, true);
            b.getArea().moveTo(b.getArea().getLength());
            return b;
        });
        FxTestSupport.runOnFx(() -> {
            settings.setSyncRepoUrl(remote.toString());
            settings.setSyncAuto(false);
            settings.setSyncEnabled(true);
            sync.settingsChanged();
        });

        SettingsSync.State state = syncNow();
        assertEquals(SettingsSync.Phase.IDLE, state.phase(), state.report().detail());
        assertEquals(4, state.report().received().size());
        assertTrue(FxTestSupport.callOnFx(() -> fx.shared.getUserDictionary().contains("zzqword")));
        assertEquals(
                "synced text",
                FxTestSupport.callOnFx(() -> fx.shared.abbreviationMap().get("zzq")));
        assertTrue(Files.isRegularFile(fx.configDir.resolve("snippets/plaintext.json")));
        assertTrue(Files.isRegularFile(fx.configDir.resolve("templates/zznote.json")));

        CommandRegistry registry = FxTestSupport.field(fx.controller, "registry");
        FxTestSupport.runOnFx(() -> registry.run("edit.expandAbbrev"));
        assertEquals(
                "synced text", FxTestSupport.callOnFx(() -> buffer.getArea().getText()));
        assertFalse(problemMarkerShown());
    }

    @Test
    @Order(3)
    void whatChangesHereReachesTheOtherComputer() throws Exception {
        FxTestSupport.runOnFx(() -> fx.shared.addUserWord("zzlocal"));
        SettingsSync.State state = syncNow();
        assertEquals(SettingsSync.Phase.IDLE, state.phase(), state.report().detail());
        assertEquals(1, state.report().sent().size());
        assertTrue(otherSyncs().ok());
        assertEquals("zzlocal\nzzqword\n", Files.readString(other.resolve("dictionary.txt")));
    }

    @Test
    @Order(4)
    void keyBindingsChangedOnEitherComputerReachTheOtherAndTheLiveKeymap() throws Exception {
        String keymap = FxTestSupport.callOnFx(settings::getKeymap);
        // As this system types the chord: a keymap with a macOS variant has Cmd there where the file has Ctrl.
        String here = KeymapManager.isMac()
                ? UserKeyBindings.toMac("C-c z", KeymapManager.hasMacVariant(KeymapManager.resolveName(keymap)))
                : "C-c z";
        writeOther(
                "keybindings.json",
                "{\"formatVersion\":2,\"keymaps\":{\"" + keymap + "\":{\"shared\":{\"file.save\":[\"C-c z\"]}},"
                        + "\"zzother\":{\"shared\":{\"file.open\":[\"C-c y\"]}}}}");
        assertTrue(otherSyncs().ok());

        SettingsSync.State state = syncNow();
        assertEquals(SettingsSync.Phase.IDLE, state.phase(), state.report().detail());
        assertEquals(
                List.of("C-c z"),
                FxTestSupport.callOnFx(
                        () -> settings.getKeyBindings().get(keymap).get("file.save")));
        KeymapManager live = FxTestSupport.field(fx.windowManager, "keymap");
        assertEquals("file.save", FxTestSupport.callOnFx(() -> live.bindings().get(here)), "used without a restart");
        assertEquals(
                List.of("C-c y"),
                FxTestSupport.callOnFx(
                        () -> settings.getKeyBindings().get("zzother").get("file.open")),
                "another keymap's binding waits for a switch to that keymap");

        FxTestSupport.runOnFx(() -> {
            Store store = UserKeys.store(settings, keymap);
            store.shared().put("file.close", List.of("C-c x"));
            UserKeys.put(settings, keymap, store);
            fx.windowManager.reloadSharedKeymap();
        });
        state = syncNow();
        assertEquals(SettingsSync.Phase.IDLE, state.phase(), state.report().detail());
        assertEquals(1, state.report().sent().size());
        assertTrue(otherSyncs().ok());
        String theirs = Files.readString(other.resolve("keybindings.json"));
        assertTrue(theirs.contains("\"file.close\" : [ \"C-c x\" ]"), theirs);
        assertTrue(theirs.contains("\"file.save\" : [ \"C-c z\" ]"), theirs);
    }

    @Test
    @Order(5)
    void macrosAreSyncedOnceTurnedOnAndRunWithoutARestart() throws Exception {
        writeOther(
                "macros.json",
                "{\"schemaVersion\":2,\"macros\":[{\"id\":\"zz-sign\",\"name\":\"ZZ Sign\",\"steps\":["
                        + "{\"kind\":\"text\",\"value\":\"regards\"}]}],\"lastId\":\"\"}");
        assertTrue(otherSyncs().ok());
        CommandRegistry registry = FxTestSupport.field(fx.controller, "registry");
        assertEquals(SettingsSync.Phase.IDLE, syncNow().phase());
        assertFalse(
                FxTestSupport.callOnFx(() -> registry.get("macro.run.zz-sign").isPresent()), "off by default");

        FxTestSupport.runOnFx(() -> settings.setSyncMacros(true));
        SettingsSync.State state = syncNow();
        assertEquals(SettingsSync.Phase.IDLE, state.phase(), state.report().detail());
        Await.until(
                () -> onFx(() -> registry.get("macro.run.zz-sign").isPresent()),
                "the synced macro has no command",
                Duration.ofSeconds(20));
        assertEquals(
                "ZZ Sign",
                FxTestSupport.callOnFx(
                        () -> fx.shared.getMacroStore().findById("zz-sign").name()));
    }

    @Test
    @Order(6)
    void aFailingSyncIsMarkedInTheStatusBarAndClearsWhenItWorksAgain() throws Exception {
        FxTestSupport.runOnFx(() -> {
            settings.setSyncRepoUrl(tmp.resolve("gone.git").toString());
            sync.settingsChanged();
        });
        SettingsSync.State failed = syncNow();
        assertEquals(SettingsSync.Phase.PROBLEM, failed.phase());
        assertEquals(SyncReport.Status.FETCH_FAILED, failed.report().status());
        assertTrue(problemMarkerShown());
        assertTrue(FxTestSupport.callOnFx(() -> fx.shared.getUserDictionary().contains("zzqword")), "data stays");

        FxTestSupport.runOnFx(() -> {
            settings.setSyncRepoUrl(remote.toString());
            sync.settingsChanged();
        });
        assertEquals(SettingsSync.Phase.IDLE, syncNow().phase());
        assertFalse(problemMarkerShown());
    }

    @Test
    @Order(7)
    void disconnectingKeepsTheDataAndStopsSyncing() throws Exception {
        FxTestSupport.runOnFx(() -> {
            settings.setSyncEnabled(false);
            sync.disconnected();
        });
        assertEquals(SettingsSync.Phase.OFF, FxTestSupport.callOnFx(sync::state).phase());
        assertTrue(FxTestSupport.callOnFx(() -> fx.shared.getUserDictionary().contains("zzlocal")));
        FxTestSupport.runOnFx(() -> fx.shared.addUserWord("zzafter"));
        assertEquals(SettingsSync.Phase.OFF, syncNow().phase());
        assertTrue(otherSyncs().ok());
        assertFalse(Files.readString(other.resolve("dictionary.txt")).contains("zzafter"));
    }

    /** {@code probe}'s answer, read on the FX thread, for a condition {@link Await} checks. */
    private static <T> T onFx(Callable<T> probe) {
        try {
            return FxTestSupport.callOnFx(probe);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
