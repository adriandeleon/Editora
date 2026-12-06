package com.editora.ui;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Predicate;

import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.stage.Window;

import com.editora.command.CommandRegistry;
import com.editora.command.KeymapManager;
import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import com.editora.editor.MenuChords;
import com.editora.perf.OffFx;
import com.editora.plugin.ActiveEditor;
import com.editora.plugin.Decorations;
import com.editora.plugin.DecoratorHandle;
import com.editora.plugin.Plugin;
import com.editora.plugin.PluginContext;
import com.editora.plugin.PluginDescriptor;
import com.editora.plugin.PluginManager;
import com.editora.plugin.ToolWindowSide;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What an enabled plugin gets from the editor: everything on {@link PluginContext} and {@link ActiveEditor},
 * the commands its manifest declares (run as real child processes — here a JVM printing its version), and
 * the isolation that keeps one failing plugin from taking the window, or the other plugins, with it.
 */
@Tag("fx")
// A plugin's setText is a whole-document rewrite worked out off the FX thread (PERF-01): in place here, so it
// lands before the next read. HandlersEditorOffFxThreadFxTest runs it where the app does.
@org.junit.jupiter.api.extension.ExtendWith(OffFxInPlace.class)
class PluginContextFxTest {

    private static final long WAIT_SECONDS = 60;

    /** What the plugins below were asked to do. */
    private static final List<String> EVENTS = new CopyOnWriteArrayList<>();

    private static volatile PluginContext context;

    /** The broken plugin's context, kept after its start threw. */
    private static volatile PluginContext brokenContext;

    /** The handle of the decorator the probe registered. */
    private static volatile DecoratorHandle probeDecorator;

    /** The thread context class loader the probe's start and command ran with. */
    private static final List<ClassLoader> LOADERS = new CopyOnWriteArrayList<>();

    /** Uses every part of the plugin API. Loaded by name through the plugin class loader's parent. */
    public static final class ProbePlugin implements Plugin {
        @Override
        public void start(PluginContext ctx) {
            context = ctx;
            EVENTS.add("probe start");
            LOADERS.add(Thread.currentThread().getContextClassLoader());
            ctx.registerCommand("ping", null, () -> {
                EVENTS.add("ping");
                LOADERS.add(Thread.currentThread().getContextClassLoader());
            });
            ctx.registerCommand("probe.dotted", "Probe: Dotted", () -> EVENTS.add("dotted"));
            ctx.bindKey("C-M-S-f8", "ping");
            ctx.bindKey(null, "ping");
            ctx.bindKey("  ", "ping");
            ctx.bindKey("C-M-S-f7", null);
            ctx.registerToolWindow(
                    "left", "Probe Left", ToolWindowSide.LEFT, new Region(), "showLeft", () -> null, true);
            ctx.registerToolWindow(
                    "right", null, ToolWindowSide.RIGHT, new Region(), " ", () -> new Label("icon"), false);
            ctx.registerToolWindow("bottom", "Probe Bottom", null, new Region(), null);
            ctx.addEditorMenuItem(
                    "Shout", editor -> editor.setText(editor.text().toUpperCase()));
            ctx.addEditorMenuItem("Boom", editor -> {
                throw new IllegalStateException("plugin menu action failed on purpose");
            });
            ctx.addEditorMenuItem(null, editor -> EVENTS.add("never"));
            ctx.addEditorMenuItem("No action", null);
            ctx.addStatusBarSegment("probe-segment", "ping");
            ctx.registerCommand("boom", "Probe: Boom", () -> {
                throw new IllegalStateException("a plugin command failed on purpose");
            });
            ctx.addStatusBarSegment("probe-plain", null);
            probeDecorator = ctx.registerDecorator(
                    "marks",
                    doc -> Decorations.builder()
                            .gutter(new Decorations.GutterMark(
                                    0, Decorations.GutterIcon.STAR, Decorations.Tint.ACCENT, null, null))
                            .build());
        }

        @Override
        public void stop() {
            EVENTS.add("probe stop");
            throw new IllegalStateException("plugin stop failed on purpose");
        }
    }

    /** A plugin that cannot start — after it has added a command, a chord and a status segment (C7). */
    public static final class BrokenPlugin implements Plugin {
        @Override
        public void start(PluginContext ctx) {
            EVENTS.add("broken start");
            brokenContext = ctx;
            ctx.registerCommand("half", "Broken: Half Registered", () -> EVENTS.add("half"));
            ctx.bindKey("C-M-S-f4", "half");
            ctx.addStatusBarSegment("broken-segment", "half");
            ctx.registerDecorator("half", doc -> Decorations.none());
            throw new IllegalStateException("plugin start failed on purpose");
        }

        @Override
        public void stop() {
            EVENTS.add("broken stop");
        }
    }

    /** Started after the broken one: shows the loop carries on. */
    public static final class LatePlugin implements Plugin {
        @Override
        public void start(PluginContext ctx) {
            EVENTS.add("late start");
        }

        @Override
        public void stop() {
            EVENTS.add("late stop");
        }
    }

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static String json(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static void plugin(Path configDir, String id, String manifestBody) throws Exception {
        Path dir = Files.createDirectories(configDir.resolve("plugins").resolve(id));
        Files.writeString(
                dir.resolve("plugin.json"), "{\"id\":\"" + id + "\",\"version\":\"1.0\"," + manifestBody + "}");
    }

    private static final class RecordingHost extends CoordinatorHostStub {
        private final CoordinatorHost window;
        final BlockingQueue<String> statuses = new LinkedBlockingQueue<>();
        final List<String> log = new CopyOnWriteArrayList<>();
        final List<String> urls = new CopyOnWriteArrayList<>();
        volatile boolean simple;
        volatile EditorBuffer active;

        RecordingHost(CoordinatorHost window) {
            this.window = window;
        }

        @Override
        public Settings settings() {
            return window.settings();
        }

        @Override
        public boolean simpleModeActive() {
            return simple;
        }

        @Override
        public EditorBuffer activeBuffer() {
            return active;
        }

        @Override
        public void setStatus(String message) {
            log.add(message);
            statuses.add(message);
        }

        @Override
        public void requestSave() {
            window.requestSave();
        }

        @Override
        public void openExternalUrl(String url) {
            urls.add(url); // never a browser
        }

        @Override
        public OverlayHost overlayHost() {
            return window.overlayHost();
        }

        @Override
        public Window window() {
            return window.window();
        }

        String await(Predicate<String> wanted) throws InterruptedException {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS);
            while (true) {
                String status = statuses.poll(Math.max(1, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
                assertNotNull(status, "no such status message arrived; seen: " + log);
                if (wanted.test(status)) {
                    return status;
                }
            }
        }
    }

    /** A window with the plugins below on disk and consented to, and a coordinator that has applied them. */
    private static final class Rig {
        final FxWindowFixture fx;
        final RecordingHost host;
        final PluginCoordinator coordinator;
        final PluginManager plugins;
        final List<Path> opened = new CopyOnWriteArrayList<>();
        final PluginDecorations decorations;
        private final AsyncTestScope scope;

        Rig(AsyncTestScope scope, Path configDir) throws Exception {
            this.scope = scope;
            String java =
                    Path.of(System.getProperty("java.home"), "bin", "java").toString();
            Files.createDirectories(configDir.resolve("plugins/probe/sub"));
            Files.createDirectories(configDir.resolve("plugins/probe/snippets"));
            Files.createDirectories(configDir.resolve("plugins/probe/templates"));
            plugin(
                    configDir,
                    "probe",
                    "\"name\":\"Probe\",\"main\":" + json(ProbePlugin.class.getName())
                            + ",\"keymap\":{\"C-M-S-f9\":\"plugin.probe.ok\"},\"commands\":["
                            + "{\"id\":\"ok\",\"title\":\"Probe: OK\",\"run\":[" + json(java) + ",\"-version\"]},"
                            + "{\"id\":\"fails\",\"title\":\" \",\"dir\":\"sub\",\"run\":[" + json(java)
                            + ",\"--editora-no-such-option\"]},"
                            + "{\"id\":\"missing\",\"run\":[\"editora-no-such-plugin-tool\"]},"
                            + "{\"id\":\"norun\",\"title\":\"Probe: Nothing\"},"
                            + "{\"id\":\" \",\"title\":\"No id\",\"run\":[\"x\"]},"
                            + "null]");
            plugin(configDir, "broken", "\"main\":" + json(BrokenPlugin.class.getName()));
            plugin(configDir, "late", "\"main\":" + json(LatePlugin.class.getName()));
            plugin(configDir, "asleep", "\"main\":" + json(LatePlugin.class.getName()));
            plugin(configDir, "ghost", "\"main\":\"no.such.PluginClass\"");

            // The window's own coordinator finds nothing enabled, so the plugins start once — in the
            // coordinator built here, whose host records instead of opening a browser.
            fx = scope.own(FxWindowFixture.create(
                    configDir, shared -> shared.getSettings().setPluginSupport(true)));
            MainController mc = fx.controller;
            host = new RecordingHost(FxTestSupport.field(mc, "coordinatorHost"));
            decorations = new PluginDecorations(new PluginDecorations.Ops() {
                @Override
                public EditorBuffer activeBuffer() {
                    return host.active;
                }

                @Override
                public void forEachBuffer(Consumer<EditorBuffer> action) {
                    if (host.active != null) {
                        action.accept(host.active);
                    }
                }

                @Override
                public Set<String> switchedOff() {
                    return Set.of();
                }

                @Override
                public void problemsChanged(EditorBuffer buffer) {}

                @Override
                public void error(String message) {}
            });
            PluginCoordinator.Ops ops = new PluginCoordinator.Ops() {
                @Override
                public PluginDecorations decorations() {
                    return decorations;
                }

                @Override
                public void openPath(Path file) {
                    opened.add(file);
                }

                @Override
                public void showError(String summary, String detail) {}
            };
            // The next launch: the store consents to them, and a fresh manager's first discover is its launch set.
            plugins = FxTestSupport.callOnFx(() -> {
                for (String id : List.of("probe", "broken", "late", "ghost")) {
                    fx.shared.getPluginStore().setEnabled(id, true);
                }
                PluginManager next = new PluginManager(
                        fx.shared.getPluginsDir(), (PluginManager.Consent) fx.shared.getPluginStore()::allows);
                next.discover();
                return next;
            });
            coordinator = FxTestSupport.callOnFx(() -> {
                return new PluginCoordinator(
                        host,
                        FxTestSupport.field(mc, "registry"),
                        FxTestSupport.field(mc, "keymap"),
                        FxTestSupport.field(mc, "snippets"),
                        FxTestSupport.field(FxTestSupport.field(mc, "templateActions"), "templates"),
                        FxTestSupport.field(mc, "toolWindows"),
                        FxTestSupport.field(mc, "statusBar"),
                        FxTestSupport.field(mc, "settingsWindow"),
                        FxTestSupport.field(mc, "config"),
                        plugins,
                        ops);
            });
            scope.onClose(() -> FxTestSupport.runOnFx(() -> {
                coordinator.disposePlugins();
                plugins.closeAll();
            }));
        }

        CommandRegistry commands() {
            return FxTestSupport.field(fx.controller, "registry");
        }

        KeymapManager keymap() {
            return FxTestSupport.field(fx.controller, "keymap");
        }

        ToolWindow toolWindow(String id) throws Exception {
            ToolWindowManager toolWindows = FxTestSupport.field(fx.controller, "toolWindows");
            return FxTestSupport.callOnFx(() -> toolWindows.getRegisteredToolWindows().stream()
                    .filter(tw -> tw.getId().equals(id))
                    .findFirst()
                    .orElse(null));
        }

        /** A buffer for {@code file}, made the active one as far as the plugin API can tell. */
        EditorBuffer open(Path file, String text) throws Exception {
            Files.writeString(file, text);
            EditorBuffer b = FxTestSupport.callOnFx(() -> {
                EditorBuffer created = new EditorBuffer();
                created.setPath(file);
                created.setContent(text);
                created.markClean();
                return created;
            });
            scope.onClose(() -> FxTestSupport.runOnFx(b::dispose));
            host.active = b;
            return b;
        }

        boolean available(ToolWindow tw) throws Exception {
            ToolWindowManager toolWindows = FxTestSupport.field(fx.controller, "toolWindows");
            Collection<ToolWindow> unavailable = FxTestSupport.field(toolWindows, "unavailable");
            return FxTestSupport.callOnFx(() -> !unavailable.contains(tw));
        }
    }

    @Test
    void aPluginsDecoratorReachesTheWindowAndAFailedStartTakesItsBack(@TempDir Path sandbox) throws Exception {
        EVENTS.clear();
        try (AsyncTestScope scope = new AsyncTestScope()) {
            Rig rig = new Rig(scope, Files.createDirectories(sandbox.resolve("config")));
            EditorBuffer b = rig.open(sandbox.resolve("a.txt"), "one\n");
            PluginDecorations.executorForTest(Runnable::run);
            try {
                FxTestSupport.runOnFx(rig.coordinator::applyPlugins);
                FxTestSupport.runOnFx(() -> {}); // the answer lands on the FX thread
                FxTestSupport.runOnFx(() -> {});
                assertTrue(PluginDecorations.decorates("probe"));
                assertTrue(FxTestSupport.callOnFx(rig.decorations::active));
                assertEquals(
                        "plugin.probe.marks",
                        FxTestSupport.callOnFx(
                                () -> b.pluginMarkup().marks().get(0).owner()),
                        "the probe's mark is drawn, under its own namespace");
                assertThrows(
                        IllegalArgumentException.class,
                        () -> brokenContext.registerDecorator(" ", doc -> Decorations.none()));

                FxTestSupport.runOnFx(() -> probeDecorator.refresh());
                FxTestSupport.runOnFx(() -> probeDecorator.refresh(sandbox.resolve("a.txt")));
                FxTestSupport.runOnFx(() -> probeDecorator.remove());
                FxTestSupport.runOnFx(() -> {});
                assertTrue(FxTestSupport.callOnFx(() -> b.pluginMarkup().isEmpty()), "removed: its mark goes");
                assertFalse(FxTestSupport.callOnFx(rig.decorations::active), "the broken one's was taken back");
            } finally {
                PluginDecorations.executorForTest(null);
            }
        }
    }

    @Test
    void anEnabledPluginGetsItsCommandsKeysToolWindowsMenuItemsAndStatusSegments(@TempDir Path sandbox)
            throws Exception {
        EVENTS.clear();
        LOADERS.clear();
        try (AsyncTestScope scope = new AsyncTestScope()) {
            Rig rig = new Rig(scope, Files.createDirectories(sandbox.resolve("config")));
            assertEquals(List.of(), EVENTS, "nothing ran in the window that had not consented yet");

            FxTestSupport.runOnFx(rig.coordinator::applyPlugins);

            // One plugin failing to start, or naming a class that does not exist, stops neither the others
            // nor the window; the one that was never enabled does not run.
            assertEquals(
                    List.of("broken start", "late start", "probe start"),
                    EVENTS.stream().filter(e -> e.endsWith(" start")).sorted().toList());
            // E7: a start that throws and a main class that is missing are both told, and kept on the row.
            assertTrue(
                    rig.host.log.stream()
                            .anyMatch(l -> l.startsWith(tr("status.plugins.startFailed", "broken", "")
                                    .strip())),
                    rig.host.log.toString());
            assertTrue(rig.host.log.contains(tr("status.plugins.failed", "ghost")), rig.host.log.toString());
            assertEquals(
                    PluginDescriptor.LoadProblem.Kind.START_FAILED,
                    rig.plugins.runtimeProblem("broken").kind());
            assertEquals(
                    PluginDescriptor.LoadProblem.Kind.MAIN_NOT_FOUND,
                    rig.plugins.runtimeProblem("ghost").kind());
            assertNull(rig.plugins.runtimeProblem("probe"));
            // C7: what the broken plugin added before it threw is taken back.
            assertTrue(rig.commands().get("plugin.broken.half").isEmpty(), "its command is gone");
            assertNull(rig.keymap().commandFor("C-M-S-f4"), "its chord is gone");
            assertEquals(Map.of(), rig.plugins.codeBindings("broken"), "and a keymap rebuild does not bring it back");
            // Its context is closed: a worker it started calling it later adds nothing to this window.
            PluginContext late = brokenContext;
            late.registerCommand("afterwards", "Broken: Afterwards", () -> {});
            FxTestSupport.runOnFx(() -> late.registerCommand("afterwardsFx", "Broken: Afterwards", () -> {}));
            FxTestSupport.runOnFx(() -> {}); // the worker's call was posted to the FX thread: let it land
            assertTrue(rig.commands().get("plugin.broken.afterwards").isEmpty(), "from a worker");
            assertTrue(rig.commands().get("plugin.broken.afterwardsFx").isEmpty(), "on the FX thread");
            StatusBar bar = FxTestSupport.field(rig.fx.controller, "statusBar");
            assertTrue(FxTestSupport.callOnFx(() -> bar.getChildren().stream()
                    .noneMatch(n -> n instanceof Label l && "broken-segment".equals(l.getText()))));

            // Commands: every id is the plugin's own, dotted or not (C5); a missing title names the plugin.
            CommandRegistry commands = rig.commands();
            assertEquals(
                    "Probe: ping",
                    commands.get("plugin.probe.ping").orElseThrow().title());
            assertEquals(
                    "Probe: Dotted",
                    commands.get("plugin.probe.probe.dotted").orElseThrow().title());
            assertTrue(commands.get("probe.dotted").isEmpty(), "a dotted id no longer escapes the namespace");
            assertEquals(
                    "Probe: OK", commands.get("plugin.probe.ok").orElseThrow().title());
            assertEquals(
                    "Probe: fails",
                    commands.get("plugin.probe.fails").orElseThrow().title());
            assertTrue(commands.get("plugin.probe. ").isEmpty(), "a declared command without an id is dropped");
            FxTestSupport.runOnFx(() -> {
                commands.run("plugin.probe.ping");
                commands.run("plugin.probe.probe.dotted");
            });
            assertTrue(EVENTS.containsAll(List.of("ping", "dotted")), EVENTS.toString());
            // A5: its own loader is the context loader while its start and its command run (ServiceLoader, JDBC…).
            ClassLoader own = rig.plugins.running("probe").classLoader();
            assertNotNull(own);
            assertEquals(List.of(own, own), LOADERS, "start, then the command");
            assertNotEquals(
                    own, FxTestSupport.callOnFx(() -> Thread.currentThread().getContextClassLoader()), "put back");
            // C12: a command that throws is reported with the plugin and the command named.
            FxTestSupport.runOnFx(() -> commands.run("plugin.probe.boom"));
            assertTrue(
                    rig.host.log.stream()
                            .anyMatch(l -> l.startsWith(tr("status.plugins.actionFailed", "Probe", "Probe: Boom", "")
                                    .strip())),
                    rig.host.log.toString());

            // Keys: from the manifest and from code; a binding without a chord or a command is ignored.
            assertEquals("plugin.probe.ok", rig.keymap().commandFor("C-M-S-f9"));
            assertEquals("plugin.probe.ping", rig.keymap().commandFor("C-M-S-f8"));
            assertNull(rig.keymap().commandFor("C-M-S-f7"));

            // Tool windows on each side, each with a toggle command; only the buffer-bound one is gated.
            ToolWindow left = rig.toolWindow("plugin.probe.left");
            ToolWindow right = rig.toolWindow("plugin.probe.right");
            ToolWindow bottom = rig.toolWindow("plugin.probe.bottom");
            assertEquals(ToolWindow.Side.LEFT, left.getSide());
            assertEquals(ToolWindow.Side.RIGHT, right.getSide());
            assertEquals(ToolWindow.Side.BOTTOM, bottom.getSide(), "no side given means the bottom");
            assertEquals(
                    tr("plugins.toolWindowCommand", "Probe Left"),
                    commands.get("plugin.probe.showLeft").orElseThrow().title());
            assertEquals(
                    tr("plugins.toolWindowCommand", "Probe"),
                    commands.get("plugin.probe.right").orElseThrow().title(),
                    "no title: the plugin's name");
            assertTrue(commands.get("plugin.probe.bottom").isPresent());
            assertFalse(rig.available(left), "registered with no editor in front");
            FxTestSupport.runOnFx(() -> rig.coordinator.gateToolWindows(true));
            assertTrue(rig.available(left));
            FxTestSupport.runOnFx(() -> rig.coordinator.gateToolWindows(false));
            assertFalse(rig.available(left));
            assertTrue(rig.available(right), "self-contained: never gated");

            // The editor's right-click items act on the buffer they were built for.
            EditorBuffer buffer = rig.open(sandbox.resolve("note.txt"), "quiet words\n");
            List<MenuItem> all = FxTestSupport.callOnFx(() -> rig.coordinator.editorMenuItems(buffer));
            assertTrue(all.get(0) instanceof SeparatorMenuItem, "apart from Print / Export");
            List<MenuItem> items = all.subList(1, all.size());
            assertEquals(
                    List.of("Shout", "Boom"),
                    items.stream().map(MenuItem::getText).toList());
            FxTestSupport.runOnFx(() -> {
                items.get(1).fire(); // throws inside the plugin: contained
                items.get(0).fire();
            });
            assertEquals("QUIET WORDS\n", FxTestSupport.callOnFx(buffer::getContent));
            assertTrue(FxTestSupport.callOnFx(buffer::isDirty), "a plugin's edit is the user's to save or undo");
            // Each row is a command too (KBD-01), which acts on the active editor as the row does on its buffer.
            assertEquals("plugin.probe.editorMenu.1", MenuChords.commandOf(items.get(0)));
            FxTestSupport.runOnFx(() -> {
                buffer.setContent("loud words\n");
                rig.fx.controller.registry.run("plugin.probe.editorMenu.1");
            });
            assertEquals("LOUD WORDS\n", FxTestSupport.callOnFx(buffer::getContent));

            // A status segment with a command runs it when clicked; one without is only a label.
            StatusBar statusBar = FxTestSupport.field(rig.fx.controller, "statusBar");
            int pingsBefore = (int) EVENTS.stream().filter("ping"::equals).count();
            FxTestSupport.runOnFx(() -> {
                for (Node n : statusBar.getChildren()) {
                    if (n instanceof Label l && l.getText().startsWith("probe-")) {
                        Event.fireEvent(l, click());
                    }
                }
            });
            assertEquals(pingsBefore + 1, EVENTS.stream().filter("ping"::equals).count());
        }
        assertTrue(EVENTS.contains("probe stop"), "closing the window stops the plugin");
        assertTrue(EVENTS.contains("late stop"), "a plugin whose stop() throws does not keep the next from stopping");
        // C7: a plugin whose start() threw has its stop() called at once, to release what it opened — and once.
        assertEquals(1, EVENTS.stream().filter("broken stop"::equals).count());
    }

    @Test
    void theContextReachesTheActiveEditorAndThePluginsOwnFolders(@TempDir Path sandbox) throws Exception {
        EVENTS.clear();
        try (AsyncTestScope scope = new AsyncTestScope()) {
            Path configDir = Files.createDirectories(sandbox.resolve("config"));
            Rig rig = new Rig(scope, configDir);
            FxTestSupport.runOnFx(rig.coordinator::applyPlugins);
            PluginContext ctx = context;
            Path pluginDir = configDir.resolve("plugins/probe");

            assertEquals(pluginDir.toRealPath(), ctx.pluginDir().toRealPath());
            assertEquals(configDir.toRealPath(), ctx.configDir().toRealPath());
            // Made by the launch discover, off the FX thread, before the plugin can ask: it used to be made on another
            // thread when asked for on the FX one, so a plugin writing into it at once could get NoSuchFileException.
            assertTrue(Files.isDirectory(pluginDir.resolve("data")), "exists before dataDir() is first called");
            Path data = FxTestSupport.callOnFx(ctx::dataDir);
            assertEquals(pluginDir.resolve("data").toRealPath(), data.toRealPath());

            ctx.log("a line for the log");
            FxTestSupport.runOnFx(() -> ctx.setStatus("hello from the probe"));
            assertTrue(rig.host.log.contains("hello from the probe"));
            ctx.openUrl(null);
            ctx.openUrl("  ");
            ctx.openUrl("https://example.test/docs"); // from a worker thread: handed to the FX thread (C8)
            FxTestSupport.drainFx();
            assertEquals(List.of("https://example.test/docs"), rig.host.urls);

            // With no editor tab in front, the active editor is empty and edits go nowhere.
            ActiveEditor none = FxTestSupport.callOnFx(ctx::activeEditor);
            FxTestSupport.runOnFx(() -> {
                assertNull(none.filePath());
                assertEquals("", none.text());
                assertEquals("", none.selectedText());
                assertEquals(-1, none.caretLine());
                none.replaceSelection("x");
                none.insertAtCaret("x");
                none.setText("x");
                none.openPath(null);
            });
            assertEquals(List.of(), rig.opened);

            Path file = sandbox.resolve("story.txt");
            EditorBuffer buffer = rig.open(file, "one\ntwo\nthree\n");
            ActiveEditor editor = FxTestSupport.callOnFx(ctx::activeEditor);
            FxTestSupport.runOnFx(() -> {
                assertEquals(toReal(file), toReal(editor.filePath()));
                assertEquals("one\ntwo\nthree\n", editor.text());
                buffer.getArea().selectRange(1, 0, 1, 3);
                assertEquals("two", editor.selectedText());
                assertEquals(2, editor.caretLine(), "1-based");
                editor.replaceSelection("TWO");
                editor.replaceSelection(null);
                buffer.getArea().moveTo(0, 0);
                editor.insertAtCaret(">> ");
                editor.insertAtCaret(null);
            });
            assertEquals(">> one\nTWO\nthree\n", FxTestSupport.callOnFx(buffer::getContent));
            FxTestSupport.runOnFx(() -> {
                editor.setText(null);
                editor.setText("replaced");
                editor.openPath(sandbox.resolve("other.txt"));
            });
            assertEquals("replaced", FxTestSupport.callOnFx(buffer::getContent));
            // A2: setText on the FX thread is applied before it returns. It used to wait for an off-FX diff, so
            // the plugin's next edit came first and the replacement was dropped. Here that diff never comes back.
            OffFx.runnerForTest((name, task) -> {});
            try {
                FxTestSupport.runOnFx(() -> {
                    editor.setText("sync");
                    editor.insertAtCaret("+");
                    assertEquals("sync+", editor.text(), "the plugin reads what it wrote");
                });
            } finally {
                OffFx.runnerForTest((name, task) -> task.run()); // as OffFxInPlace set it
            }
            assertEquals("sync+", FxTestSupport.callOnFx(buffer::getContent));
            assertEquals(List.of(sandbox.resolve("other.txt")), rig.opened);

            // C2: an editor asked for before a tab switch stays on its buffer — a formatter finishing later
            // writes into the file it started on, not into whatever tab is in front by then.
            EditorBuffer other = rig.open(sandbox.resolve("other-tab.txt"), "untouched\n");
            FxTestSupport.runOnFx(() -> editor.setText("formatted"));
            assertEquals("formatted", FxTestSupport.callOnFx(buffer::getContent));
            assertEquals("untouched\n", FxTestSupport.callOnFx(other::getContent));
            ActiveEditor onOther = FxTestSupport.callOnFx(ctx::activeEditor);
            FxTestSupport.runOnFx(other::dispose); // the tab closes before the plugin's work is done
            FxTestSupport.runOnFx(() -> {
                onOther.setText("too late");
                assertEquals("", onOther.text(), "a closed buffer reads as empty");
            });
            assertEquals("formatted", FxTestSupport.callOnFx(buffer::getContent), "and nothing else is written");
            host(rig).active = buffer;
            FxTestSupport.runOnFx(() -> editor.setText("replaced"));

            // C8: a read off the JavaFX thread is refused, not raced.
            Assertions.assertThrows(IllegalStateException.class, editor::text);

            // A buffer the user cannot edit is not edited by a plugin either.
            FxTestSupport.runOnFx(() -> {
                buffer.setReadOnly(true);
                editor.setText("forced");
                editor.insertAtCaret("forced");
                editor.replaceSelection("forced");
            });
            assertEquals("replaced", FxTestSupport.callOnFx(buffer::getContent));
        }
    }

    private static RecordingHost host(Rig rig) {
        return rig.host;
    }

    private static String toReal(Path p) {
        try {
            return p.toRealPath().toString();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void aDeclaredCommandRunsItsProgramAndReportsHowItEnded(@TempDir Path sandbox) throws Exception {
        EVENTS.clear();
        try (AsyncTestScope scope = new AsyncTestScope()) {
            Rig rig = new Rig(scope, Files.createDirectories(sandbox.resolve("config")));
            FxTestSupport.runOnFx(rig.coordinator::applyPlugins);
            CommandRegistry commands = rig.commands();

            rig.host.statuses.clear();
            FxTestSupport.runOnFx(() -> commands.run("plugin.probe.ok"));
            assertEquals(tr("status.plugins.running", "Probe: OK"), rig.host.await(s -> true));
            // C9: what it printed reaches the user (java -version writes its version to stderr).
            String done = rig.host.await(s -> true);
            assertTrue(done.startsWith(tr("status.plugins.cmdOutput", "Probe: OK", "")), done);
            assertTrue(done.contains("version"), done);

            // No title: the plugin and the id name it. A non-zero exit is a failure, with the code and output.
            FxTestSupport.runOnFx(() -> commands.run("plugin.probe.fails"));
            assertEquals(tr("status.plugins.running", "Probe: fails"), rig.host.await(s -> true));
            String failedRun = rig.host.await(s -> true);
            assertTrue(failedRun.startsWith(tr("status.plugins.cmdFailedOutput", "Probe: fails", 1, "")), failedRun);

            // A program that is not installed is a failure too, not a silent nothing.
            FxTestSupport.runOnFx(() -> commands.run("plugin.probe.missing"));
            assertEquals(tr("status.plugins.running", "Probe: missing"), rig.host.await(s -> true));
            String failed = rig.host.await(s -> true);
            assertTrue(
                    failed.startsWith(tr("status.plugins.cmdFailed", "").strip())
                            || failed.startsWith(tr("status.plugins.cmdFailedOutput", "Probe: missing", -1, "")),
                    failed);

            // A command that declares nothing to run does nothing.
            FxTestSupport.runOnFx(() -> commands.run("plugin.probe.norun"));
            FxTestSupport.drainFx();
            assertTrue(rig.host.statuses.isEmpty(), rig.host.statuses.toString());
        }
    }

    @Test
    void pluginsStayOffInSimpleModeAndTheMasterSwitchSaysWhatItDid(@TempDir Path sandbox) throws Exception {
        EVENTS.clear();
        try (AsyncTestScope scope = new AsyncTestScope()) {
            Rig rig = new Rig(scope, Files.createDirectories(sandbox.resolve("config")));
            rig.host.simple = true;
            assertFalse(rig.coordinator.isEnabled());
            FxTestSupport.runOnFx(() -> {
                rig.coordinator.applyPlugins();
                rig.coordinator.browse();
                rig.coordinator.installFromDisk();
            });
            assertEquals(List.of(), EVENTS, "nothing was started");
            // A5: Simple mode says so — the switch on the page is on, "Enable plugins first" was wrong.
            assertEquals(List.of(tr("status.plugins.simpleMode"), tr("status.plugins.simpleMode")), rig.host.log);
            assertEquals(List.of(), FxTestSupport.callOnFx(() -> rig.coordinator.editorMenuItems(null)));

            rig.host.simple = false;
            Settings settings = rig.fx.shared.getSettings();
            FxTestSupport.runOnFx(rig.coordinator::toggleSupport);
            assertFalse(settings.isPluginSupport());
            assertEquals(tr("status.toggle.plugins", tr("common.off")), rig.host.log.get(2));
            assertFalse(rig.coordinator.isEnabled());
            FxTestSupport.runOnFx(rig.coordinator::toggleSupport);
            assertTrue(settings.isPluginSupport());
            assertEquals(tr("status.toggle.plugins", tr("common.on")), rig.host.log.get(3));
        }
    }

    private static MouseEvent click() {
        return new MouseEvent(
                MouseEvent.MOUSE_CLICKED,
                1,
                1,
                1,
                1,
                MouseButton.PRIMARY,
                1,
                false,
                false,
                false,
                false,
                false,
                false,
                false,
                false,
                false,
                true, // still since the press: a click, not the end of a drag
                null);
    }
}
