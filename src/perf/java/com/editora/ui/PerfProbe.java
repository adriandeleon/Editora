package com.editora.ui;

import java.lang.management.ManagementFactory;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import javafx.application.Platform;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.input.KeyEvent;

import com.editora.editor.EditorBuffer;
import org.fxmisc.richtext.CodeArea;

/**
 * Headless performance probe: boots a real Editora window on the headless glass platform and measures one
 * scenario (typing, scrolling, idle, highlighting, opening a large file, memory per tab, Find, save).
 *
 * <p>Not a test and not built by Maven: {@code scripts/perf-ab.sh} compiles this one source against each build's
 * {@code target/classes} and {@code target/test-classes} (it uses the test fixtures {@link FxWindowFixture} and
 * {@link FxTestSupport}, hence the package), so the same measurement code runs against the release being cut and
 * the previous release tag. It lives outside {@code src/test/java} because it paces input with real sleeps, which
 * the tests may not (QUAL-07). {@code PerfProbeCompilesTest} keeps it compiling against the current tree.
 *
 * <p><b>Baselines.</b> Anything that changed between releases is reached by reflection (the {@code SearchMatcher}
 * package, the window fixture's {@code create} overloads, optional editor toggles), so the current source still
 * compiles against an older build. When a baseline lacks something this file needs at compile time, the script
 * falls back to the baseline's own copy of this file, if it has one.
 *
 * <p>Output: human-readable {@code PROBE ...} lines, and one {@code METRIC <key> <value>} line per number the A/B
 * script compares. Every metric is lower-is-better. Run by hand:
 *
 * <pre>
 * java -Dglass.platform=Headless -Dprism.order=sw -Djava.awt.headless=true -Dprobe.work=DIR -Dprobe.src=SRC_ROOT \
 *     -cp PROBE_CLASSES:target/classes:target/test-classes:DEPS com.editora.ui.PerfProbe typing 2000
 * </pre>
 *
 * Modes: {@code typing LINES | scroll LINES | idle | hl LINES | open MB | memory TABS | find MB | save | bare LINES
 * | agent CHUNKS | heap | ade-start SESSIONS}
 * and the diagnostics {@code histo TABS | canvases TABS | console}. {@code -Dprobe.jfr=FILE} dumps a running JFR
 * recording (start one with {@code -XX:StartFlightRecording}) before the JVM halts.
 */
public final class PerfProbe {

    static FxWindowFixture fx;
    static Thread fxThread;
    /** The {@code com/editora} source directory whose files are the probe's input text. */
    static Path src;

    /**
     * The Java text the typing, open, find and highlight modes repeat: a frozen copy of v0.29.0's
     * {@code EditorBuffer.java}. They read the live file before, so splitting it into helpers (half its lines) moved
     * every one of their numbers with no change to the code they measure.
     */
    static Path fixture;

    public static void main(String[] args) throws Exception {
        String mode = args[0];
        src = Path.of(System.getProperty("probe.src", "src/main/java/com/editora"));
        fixture = Path.of(System.getProperty("probe.fixture", "src/perf/fixtures/EditorBuffer-v0.29.0.java.txt"));
        FxTestSupport.bootToolkit();
        Path cfg = Files.createTempDirectory("editora-probe-cfg");
        Files.writeString(
                cfg.resolve("settings.json"),
                System.getProperty(
                        "probe.settings",
                        mode.equals("agent")
                                ? agentSettings()
                                : mode.equals("ade-start") ? adeStartSettings() : defaultSettings()));
        long t0 = System.nanoTime();
        fx = createFixture(cfg);
        long buildMs = (System.nanoTime() - t0) / 1_000_000;
        out("window build: %d ms", buildMs);
        metric("window.build_ms", buildMs);
        fxThread = FxTestSupport.callOnFx(Thread::currentThread);
        FxTestSupport.runOnFx(() -> {
            javafx.stage.Window w = tabPane().getScene().getWindow();
            if (w instanceof javafx.stage.Stage s) {
                s.setWidth(1600);
                s.setHeight(1000);
            }
            out("window showing=%s size=%.0fx%.0f", w.isShowing(), w.getWidth(), w.getHeight());
        });
        settle(1500);
        try {
            switch (mode) {
                case "typing" -> typing(Integer.parseInt(args[1]));
                case "scroll" -> scroll(Integer.parseInt(args[1]));
                case "idle" -> idle();
                case "hl" -> hl(Integer.parseInt(args[1]));
                case "console" -> console();
                case "find" -> find(Integer.parseInt(args[1]));
                case "save" -> save();
                case "histo" -> histo(Integer.parseInt(args[1]));
                case "canvases" -> canvases(Integer.parseInt(args[1]));
                case "bare" -> bare(Integer.parseInt(args[1]));
                case "memory" -> memory(Integer.parseInt(args[1]));
                case "open" -> open(Double.parseDouble(args[1]));
                case "agent" -> agent(Integer.parseInt(args[1]));
                case "heap" -> heap();
                case "ade-start" -> adeStart(args.length > 1 ? Integer.parseInt(args[1]) : 4);
                default -> throw new IllegalArgumentException(mode);
            }
            out("done");
        } catch (Throwable e) {
            out("FAILED %s", e);
            e.printStackTrace(System.out);
            System.out.flush();
            Runtime.getRuntime().halt(1);
        } finally {
            System.out.flush();
            String jfrOut = System.getProperty("probe.jfr");
            if (jfrOut != null) {
                for (var r : jdk.jfr.FlightRecorder.getFlightRecorder().getRecordings()) {
                    try {
                        r.dump(Path.of(jfrOut));
                        out("JFR recording dumped to %s", jfrOut);
                    } catch (Exception e) {
                        e.printStackTrace(System.out);
                    }
                }
            }
            System.out.flush();
            Runtime.getRuntime().halt(0);
        }
    }

    /** Settings at the build's own current schema, so neither side runs a migration: each gets its shipped defaults. */
    static String defaultSettings() {
        try {
            int v = Class.forName("com.editora.config.Settings").getField("SCHEMA_VERSION").getInt(null);
            return "{\"schemaVersion\":" + v + "}";
        } catch (ReflectiveOperationException e) {
            return "{}";
        }
    }

    /**
     * {@link #defaultSettings} with AI and the AI Agent on and the agent command set to {@link StreamAgent}, a child JVM
     * on this probe's own class path that streams a reply without a model.
     */
    static String agentSettings() {
        return agentSettings(List.of(), "");
    }

    /**
     * {@link #agentSettings()} with {@code agentArgs} after {@link StreamAgent}'s class name, and {@code more} (JSON
     * members, each with a leading comma) added.
     */
    static String agentSettings(List<String> agentArgs, String more) {
        String d = defaultSettings();
        List<String> argv = new ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Xshare:auto",
                "-XX:TieredStopAtLevel=1",
                "-cp",
                absoluteClassPath(),
                StreamAgent.class.getName()));
        argv.addAll(agentArgs);
        StringBuilder cmd = new StringBuilder();
        for (String a : argv) {
            cmd.append(cmd.length() > 0 ? " " : "").append('"').append(a).append('"');
        }
        return d.substring(0, d.length() - 1) + (d.length() > 2 ? "," : "")
                + "\"aiEnabled\":true,\"agentSupport\":true,\"agentCommand\":\"" + jsonText(cmd.toString()) + "\""
                + more + "}";
    }

    /** {@code s} as the inside of a JSON string. */
    static String jsonText(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    /**
     * This probe's class path with every entry made absolute. The agent process starts in the probe's project folder,
     * where a relative entry finds nothing: the agent then never answers, and the turn ends at once with nothing to
     * measure.
     */
    static String absoluteClassPath() {
        StringBuilder cp = new StringBuilder();
        for (String e : System.getProperty("java.class.path").split(java.io.File.pathSeparator)) {
            if (!e.isEmpty()) {
                cp.append(cp.length() > 0 ? java.io.File.pathSeparator : "")
                        .append(Path.of(e).toAbsolutePath());
            }
        }
        return cp.toString();
    }

    /** {@code FxWindowFixture.create(dir, zen, expert, simple, targets[, noSession], onBuilt)}, whichever exists. */
    static FxWindowFixture createFixture(Path cfg) throws Exception {
        Consumer<Object> none = c -> {};
        for (Method m : FxWindowFixture.class.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (!m.getName().equals("create") || p.length < 6 || p[0] != Path.class) {
                continue;
            }
            m.setAccessible(true);
            if (p.length == 7 && p[5] == boolean.class) {
                return (FxWindowFixture) m.invoke(null, cfg, false, false, false, List.of(), true, none);
            }
            if (p.length == 6 && p[4] == List.class) {
                return (FxWindowFixture) m.invoke(null, cfg, false, false, false, List.of(), none);
            }
        }
        throw new IllegalStateException("no FxWindowFixture.create(Path, ...) this probe knows");
    }

    // ---------------------------------------------------------------- scenarios

    static void typing(int lines) throws Exception {
        String k = "typing-" + lines;
        EditorBuffer b = openJava(lines);
        if (System.getProperty("probe.nolinehl") != null) {
            FxTestSupport.runOnFx(() -> invokeOptional(b, "setLineHighlightOn", false));
            out("[typing] line highlighter OFF");
        }
        if (System.getProperty("probe.noguides") != null) {
            FxTestSupport.runOnFx(() -> invokeOptional(b, "setIndentGuidesVisible", false));
            out("[typing] indent guides OFF");
        }
        FxTestSupport.runOnFx(() -> {
            CodeArea a = b.getFocusedArea();
            a.requestFocus();
            int par = a.getParagraphs().size() / 2;
            a.moveTo(par, a.getParagraphLength(par));
            a.requestFollowCaret();
        });
        settle(1000);
        out("[typing %d lines] large=%s chars=%d", lines, b.isLargeFile(),
                FxTestSupport.callOnFx(() -> b.getFocusedArea().getLength()));
        // A: unpaced dispatch micro-benchmark
        for (int i = 0; i < 300; i++) {
            fire(b, 'x');
        }
        List<Double> us = new ArrayList<>();
        for (int i = 0; i < 500; i++) {
            us.add(fire(b, (char) ('a' + (i % 26))));
        }
        metric(k + ".dispatch_us", dist("[typing " + lines + "] KEY_TYPED dispatch (µs)", us));
        settle(3000);
        // B: paced typing at ~16 keys/s with the FX thread sampled. Frames are counted from the scene's
        // PerformanceTracker: a regression can hide in the render pass, which FX busy time does not see.
        int keys = 300;
        AtomicInteger pulses = pulseCounter();
        AtomicInteger frames = frameCounter();
        Sampler s = new Sampler();
        long cpu0 = cpu();
        long alloc0 = fxAllocated();
        s.start();
        for (int i = 0; i < keys; i++) {
            char ch = (i % 9 == 8) ? ' ' : (char) ('a' + (i % 26));
            Platform.runLater(() -> fireRaw(b.getFocusedArea(), ch));
            Thread.sleep(60);
        }
        Thread.sleep(1500); // let debounced work land inside the window
        s.stop();
        double cpuMs = (cpu() - cpu0) / 1e6 / keys;
        double allocKb = (fxAllocated() - alloc0) / 1024.0 / keys;
        out("[typing %d] paced: %d keys, FX busy %.2f ms/key, process CPU %.2f ms/key, FX alloc %.0f KB/key, pulses=%d",
                lines, keys, s.busyMs() / keys, cpuMs, allocKb, pulses.get());
        out("[typing %d] rendered frames=%d (%.2f/key)", lines, frames.get(), frames.get() / (double) keys);
        metric(k + ".fx_ms_per_key", s.busyMs() / keys);
        metric(k + ".cpu_ms_per_key", cpuMs);
        metric(k + ".fx_alloc_kb_per_key", allocKb);
        metric(k + ".frames_per_key", frames.get() / (double) keys);
        metric(k + ".pulses_per_key", pulses.get() / (double) keys);
        metric(k + ".longest_stall_ms", s.longestMs());
        s.report("[typing " + lines + "]", keys);
        // C: Enter (auto-indent path)
        Sampler s2 = new Sampler();
        s2.start();
        for (int i = 0; i < 60; i++) {
            Platform.runLater(() -> b.getFocusedArea().replaceSelection("\n"));
            Thread.sleep(80);
        }
        Thread.sleep(1500);
        s2.stop();
        out("[typing %d] newline insert: FX busy %.2f ms/op", lines, s2.busyMs() / 60);
        metric(k + ".newline_fx_ms", s2.busyMs() / 60);
        s2.report("[newline " + lines + "]", 60);
    }

    static void scroll(int lines) throws Exception {
        String k = "scroll-" + lines;
        EditorBuffer b = openJava(lines);
        FxTestSupport.runOnFx(() -> b.getFocusedArea().requestFocus());
        settle(1000);
        AtomicInteger pulses = pulseCounter();
        AtomicInteger frames = frameCounter();
        for (int i = 0; i < 200; i++) { // warm-up
            Platform.runLater(() -> b.getFocusedArea().scrollYBy(90));
            Thread.sleep(16);
        }
        settle(1500);
        pulses.set(0);
        frames.set(0);
        int steps = 600;
        Sampler s = new Sampler();
        long cpu0 = cpu();
        long alloc0 = fxAllocated();
        s.start();
        for (int i = 0; i < steps; i++) {
            Platform.runLater(() -> b.getFocusedArea().scrollYBy(90)); // ~5 lines per frame
            Thread.sleep(16);
        }
        Thread.sleep(800);
        s.stop();
        double cpuMs = (cpu() - cpu0) / 1e6 / steps;
        double allocKb = (fxAllocated() - alloc0) / 1024.0 / steps;
        out("[scroll %d] smooth: %d steps, FX busy %.2f ms/step, CPU %.2f ms/step, FX alloc %.0f KB/step, pulses=%d, frames=%d",
                lines, steps, s.busyMs() / steps, cpuMs, allocKb, pulses.get(), frames.get());
        metric(k + ".fx_ms_per_step", s.busyMs() / steps);
        metric(k + ".cpu_ms_per_step", cpuMs);
        metric(k + ".fx_alloc_kb_per_step", allocKb);
        s.report("[scroll " + lines + "]", steps);
        int jumps = 40;
        java.util.Random rnd = new java.util.Random(7);
        int pars = FxTestSupport.callOnFx(() -> b.getFocusedArea().getParagraphs().size());
        Sampler s2 = new Sampler();
        s2.start();
        for (int i = 0; i < jumps; i++) {
            int p = rnd.nextInt(pars);
            Platform.runLater(() -> b.getFocusedArea().showParagraphAtTop(p));
            Thread.sleep(250);
        }
        s2.stop();
        out("[scroll %d] far jumps: FX busy %.2f ms/jump", lines, s2.busyMs() / jumps);
        metric(k + ".jump_fx_ms", s2.busyMs() / jumps);
        s2.report("[jump " + lines + "]", jumps);
    }

    /** Control: an unadorned RichTextFX CodeArea with the same text, window size and pacing (machine noise check). */
    static void bare(int lines) throws Exception {
        String text = javaText(lines);
        CodeArea a = FxTestSupport.callOnFx(() -> {
            CodeArea area = new CodeArea();
            area.replaceText(text);
            javafx.stage.Stage st = new javafx.stage.Stage();
            st.setScene(new javafx.scene.Scene(
                    new javafx.scene.layout.StackPane(new org.fxmisc.flowless.VirtualizedScrollPane<>(area)), 1600, 1000));
            st.show();
            int par = area.getParagraphs().size() / 2;
            area.moveTo(par, area.getParagraphLength(par));
            area.requestFollowCaret();
            area.requestFocus();
            return area;
        });
        settle(2000);
        for (int i = 0; i < 300; i++) {
            FxTestSupport.runOnFx(() -> fireRaw(a, 'x'));
        }
        settle(1500);
        int keys = 300;
        Sampler s = new Sampler();
        s.start();
        for (int i = 0; i < keys; i++) {
            char ch = (i % 9 == 8) ? ' ' : (char) ('a' + (i % 26));
            Platform.runLater(() -> fireRaw(a, ch));
            Thread.sleep(60);
        }
        Thread.sleep(1500);
        s.stop();
        out("[bare %d] paced typing: FX busy %.2f ms/key", lines, s.busyMs() / keys);
        metric("bare-" + lines + ".control_fx_ms_per_key", s.busyMs() / keys);
        for (int i = 0; i < 200; i++) {
            Platform.runLater(() -> a.scrollYBy(90));
            Thread.sleep(16);
        }
        settle(1000);
        int steps = 600;
        Sampler s2 = new Sampler();
        s2.start();
        for (int i = 0; i < steps; i++) {
            Platform.runLater(() -> a.scrollYBy(90));
            Thread.sleep(16);
        }
        Thread.sleep(800);
        s2.stop();
        out("[bare %d] smooth scroll: FX busy %.2f ms/step", lines, s2.busyMs() / steps);
        metric("bare-" + lines + ".control_scroll_fx_ms_per_step", s2.busyMs() / steps);
    }

    /** Waits until the process stops burning CPU; returns {wallMs, cpuMs}. */
    static double[] quiet() throws Exception {
        long t0 = System.nanoTime();
        long c0 = cpu();
        long last = c0;
        int calm = 0;
        long lastBusy = t0;
        while (calm < 6 && System.nanoTime() - t0 < 180_000_000_000L) {
            Thread.sleep(100);
            long c = cpu();
            if (c - last < 12_000_000) {
                calm++;
            } else {
                calm = 0;
                lastBusy = System.nanoTime();
            }
            last = c;
        }
        return new double[] {(lastBusy - t0) / 1e6, (cpu() - c0) / 1e6};
    }

    static void hl(int lines) throws Exception {
        String k = "hl-" + lines;
        Path f = work("hl").resolve("Sample" + lines + ".java");
        Files.writeString(f, javaText(lines));
        openPath(f);
        Sampler s0 = new Sampler();
        s0.start();
        waitLoaded();
        double[] q = quiet();
        s0.stop();
        EditorBuffer b = active();
        out("[hl %d] after load: background settles after %.0f ms wall, %.0f ms CPU; FX busy %.0f ms, longest stall %.0f ms",
                lines, q[0], q[1], s0.busyMs(), s0.longestMs());
        metric(k + ".load_settle_ms", q[0]);
        metric(k + ".load_cpu_ms", q[1]);
        metric(k + ".load_fx_ms", s0.busyMs());
        for (String where : new String[] {"top", "top", "middle", "end"}) {
            Sampler s = new Sampler();
            s.start();
            FxTestSupport.runOnFx(() -> {
                CodeArea a = b.getFocusedArea();
                int pars = a.getParagraphs().size();
                int par = where.equals("top") ? 12 : where.equals("middle") ? pars / 2 : pars - 3;
                a.insertText(par, 0, "x");
            });
            q = quiet();
            s.stop();
            out("[hl %d] one edit at %s: settles after %.0f ms wall, %.0f ms CPU; FX busy %.0f ms, longest stall %.0f ms",
                    lines, where, q[0], q[1], s.busyMs(), s.longestMs());
            if (!where.equals("top")) {
                metric(k + ".edit_" + where + "_cpu_ms", q[1]);
            }
            if (where.equals("middle")) {
                s.report("[hl-edit " + lines + "]", 1);
            }
        }
        // sustained typing at the top: does each keystroke restart an O(document) pass?
        long c0 = cpu();
        Sampler s = new Sampler();
        s.start();
        for (int i = 0; i < 100; i++) {
            Platform.runLater(() -> b.getFocusedArea().insertText(12, 0, "y"));
            Thread.sleep(150);
        }
        q = quiet();
        s.stop();
        double cpuPerEdit = (cpu() - c0) / 1e6 / 100;
        out("[hl %d] 100 edits at top, 150 ms apart: %.0f ms CPU per edit; FX busy %.1f ms/edit; longest stall %.0f ms",
                lines, cpuPerEdit, s.busyMs() / 100, s.longestMs());
        metric(k + ".top_edits_cpu_ms_per_edit", cpuPerEdit);
        metric(k + ".top_edits_fx_ms_per_edit", s.busyMs() / 100);
        s.report("[hl-top " + lines + "]", 100);
    }

    static void find(int mb) throws Exception {
        // The window's startup work first: v0.29.0 frees ~3 MB a few seconds in, and while that overlapped the
        // queries a 'return' result read as 0 MB held instead of 2.75 (issue #1860).
        settle(5000);
        String unit = Files.readString(fixture);
        StringBuilder sb = new StringBuilder();
        while (sb.length() < mb * 1048576L) {
            sb.append(unit);
        }
        String text = sb.toString();
        // com.editora.text.SearchMatcher today; com.editora.editor.SearchMatcher in older builds.
        Method search = searchMethod();
        for (String q : new String[] {"e", " ", "return", "EditorBuffer"}) {
            double base = liveMb();
            long t0 = System.nanoTime();
            Object r = search.invoke(null, text, q, false, false, false);
            long ms = (System.nanoTime() - t0) / 1_000_000;
            double held = liveMb() - base;
            Object matches = null;
            for (var m : r.getClass().getDeclaredMethods()) {
                if (m.getParameterCount() == 0 && java.util.Collection.class.isAssignableFrom(m.getReturnType())) {
                    m.setAccessible(true);
                    matches = m.invoke(r);
                }
            }
            out("[find %d MB] query '%s': %d ms, %s matches, result holds %.0f MB", mb, q, ms,
                    matches == null ? "?" : String.valueOf(((java.util.Collection<?>) matches).size()), held);
            String name = q.isBlank() ? "space" : q;
            metric("find-" + mb + "mb." + name + "_ms", ms);
            metric("find-" + mb + "mb." + name + "_held_mb", Math.max(0, held));
            java.lang.ref.Reference.reachabilityFence(r);
        }
    }

    static Method searchMethod() throws Exception {
        for (String cls : new String[] {"com.editora.text.SearchMatcher", "com.editora.editor.SearchMatcher"}) {
            try {
                Method m = Class.forName(cls)
                        .getDeclaredMethod("search", String.class, String.class, boolean.class, boolean.class, boolean.class);
                m.setAccessible(true);
                return m;
            } catch (ClassNotFoundException | NoSuchMethodException e) {
                // try the next home
            }
        }
        throw new IllegalStateException("no SearchMatcher.search(String, String, boolean, boolean, boolean)");
    }

    static void save() throws Exception {
        EditorBuffer b = openJava(2000);
        FxTestSupport.runOnFx(() -> {
            b.getFocusedArea().requestFocus();
            b.getFocusedArea().insertText(0, 0, "// x\n");
        });
        settle(2500);
        List<Double> fxMs = new ArrayList<>();
        List<Double> cpuMs = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            Sampler s = new Sampler();
            long c0 = cpu();
            s.start();
            boolean ran = runCommand("file.save");
            Thread.sleep(2500);
            s.stop();
            double c = (cpu() - c0) / 1e6;
            out("[save] #%d ran=%s: FX busy %.1f ms in the 2.5 s after save; CPU %.0f ms; longest stall %.1f ms",
                    i, ran, s.busyMs(), c, s.longestMs());
            fxMs.add(s.busyMs());
            cpuMs.add(c);
            s.report("[save" + i + "]", 1);
            FxTestSupport.runOnFx(() -> b.getFocusedArea().insertText(0, 0, "// y\n"));
            settle(2500);
        }
        metric("save.fx_ms", median(fxMs));
        metric("save.cpu_ms", median(cpuMs));
    }

    static void idle() throws Exception {
        EditorBuffer b = openJava(9000);
        FxTestSupport.runOnFx(() -> b.getFocusedArea().requestFocus());
        settle(5000);
        AtomicInteger pulses = pulseCounter();
        AtomicInteger frames = frameCounter();
        int recv0 = pulseReceiverCount();
        long cpu0 = cpu();
        Sampler s = new Sampler();
        s.start();
        Thread.sleep(20000);
        s.stop();
        double cpuMs = (cpu() - cpu0) / 1e6;
        out("[idle] 20 s focused editor: FX busy %.1f ms total (%.2f%%), process CPU %.1f ms (%.2f%% of a core), pulses=%d, frames=%d, pulse receivers %d -> %d",
                s.busyMs(), s.busyMs() / 200.0, cpuMs, cpuMs / 200.0, pulses.get(), frames.get(), recv0, pulseReceiverCount());
        metric("idle.fx_ms_per_20s", s.busyMs());
        metric("idle.cpu_pct_of_core", cpuMs / 200.0);
        metric("idle.pulses_per_20s", pulses.get());
        metric("idle.frames_per_20s", frames.get());
        s.report("[idle]", 1);
        threads("[idle]");
    }

    /**
     * The IDE's agent panel: opening it (the tool window's first build and show), then one reply of {@code chunks}
     * pieces streamed by {@link StreamAgent} at about 200 a second, as a fast model does. A first, short turn starts
     * the agent process, so the measured turn is the panel's own work.
     */
    static void agent(int chunks) throws Exception {
        Object coordinator = FxTestSupport.field(fx.controller, "agentCoordinator");
        AtomicInteger frames0 = frameCounter();
        long t0 = System.nanoTime();
        if (!runCommand("tool.agent")) {
            throw new IllegalStateException("tool.agent did not run (is the agent on?)");
        }
        FxTestSupport.runOnFx(() -> {}); // the pulse that lays the panel out
        settle(0);
        double openMs = (System.nanoTime() - t0) / 1e6;
        out("[agent] panel open %.1f ms, frames %d", openMs, frames0.get());
        metric("agent.open_ms", openMs);
        settle(1500);
        agentTurn(coordinator, "warm 20", 120_000);
        settle(2000);
        AtomicInteger frames = frameCounter();
        AtomicInteger pulses = pulseCounter();
        Sampler s = new Sampler();
        long cpu0 = cpu();
        long alloc0 = fxAllocated();
        s.start();
        long turn0 = System.nanoTime();
        agentTurn(coordinator, "stream " + chunks, 120_000);
        double turnMs = (System.nanoTime() - turn0) / 1e6;
        Thread.sleep(500);
        s.stop();
        double paced = chunks * 5.0; // the agent's own pacing
        double cpuMs = (cpu() - cpu0) / 1e6;
        double allocKbPerChunk = (fxAllocated() - alloc0) / 1024.0 / chunks;
        long chars = FxTestSupport.callOnFx(() -> (Long) FxTestSupport.call(
                FxTestSupport.call(coordinator, "panel", new Class<?>[] {}), "transcriptChars", new Class<?>[] {}));
        if (chars < chunks * 6L) { // each chunk is six words
            throw new IllegalStateException("the agent streamed " + chars + " characters for " + chunks
                    + " chunks: it did not answer (see the agent's stderr), so there is nothing to measure");
        }
        out("[agent %d] turn %.0f ms (paced %.0f), FX busy %.1f ms (%.3f ms/chunk), CPU %.0f ms, FX alloc %.1f KB/chunk, frames %d, pulses %d, chars %d",
                chunks, turnMs, paced, s.busyMs(), s.busyMs() / chunks, cpuMs, allocKbPerChunk, frames.get(),
                pulses.get(), chars);
        metric("agent.turn_overrun_ms", Math.max(0, turnMs - paced));
        metric("agent.fx_ms_per_100_chunks", s.busyMs() / chunks * 100);
        metric("agent.cpu_ms_per_100_chunks", cpuMs / chunks * 100);
        metric("agent.fx_alloc_kb_per_chunk", allocKbPerChunk);
        metric("agent.frames_per_100_chunks", frames.get() * 100.0 / chunks);
        metric("agent.longest_stall_ms", s.longestMs());
        s.report("[agent " + chunks + "]", chunks);
    }

    /** Sends {@code prompt} through the coordinator and waits for its turn to end. */
    static void agentTurn(Object coordinator, String prompt, long timeoutMs) throws Exception {
        FxTestSupport.runOnFx(() -> FxTestSupport.call(coordinator, "sendPrompt", new Class<?>[] {String.class}, prompt));
        long end = System.currentTimeMillis() + timeoutMs;
        boolean started = false;
        while (System.currentTimeMillis() < end) {
            boolean running = FxTestSupport.callOnFx(
                    () -> (Boolean) FxTestSupport.call(coordinator, "turnRunning", new Class<?>[] {}));
            if (running) {
                started = true;
            } else if (started) {
                return;
            }
            Thread.sleep(started ? 5 : 20);
        }
        throw new IllegalStateException("the agent's turn '" + prompt + "' did not end (started=" + started + ")");
    }

    /** Where {@link StreamAgent} writes when it heard what ({@link #adeStart}); made by {@link #adeStartSettings}. */
    static Path adeTimes;

    /**
     * {@link #agentSettings()} for {@link #adeStart}: the stand-in agent writes its times into {@link #adeTimes}, and
     * {@code -Dprobe.claude=PROGRAM} becomes the Claude Code CLI agent's program.
     */
    static String adeStartSettings() {
        try {
            adeTimes = work("ade-times");
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        String claude = System.getProperty("probe.claude", "");
        return agentSettings(
                List.of("--times", adeTimes.toString()),
                claude.isBlank() ? "" : ",\"claudeCliAgentCommand\":\"" + jsonText(claude) + "\"");
    }

    /**
     * One ADE session's start, in ms from its New session command: the command's FX work, the chat shown, the agent's
     * process started (tracked by Editora), its session ready (adopted), its first reply chunk in the transcript, and
     * what the agent heard and answered when ({@link StreamAgent}'s keys: {@code jvm} (its JVM's start), {@code main},
     * {@code initialize}, {@code initialize.answered}, {@code session/new}, {@code session/new.answered},
     * {@code session/prompt}, {@code first_chunk}). NaN where not known.
     */
    record AdeRun(double fx, double shown, double process, double ready, double token, Map<String, Double> agent) {

        double at(String what) {
            return agent.getOrDefault(what, Double.NaN);
        }

        /**
         * Editora's share of the time to the first token: all of it but the agent's own work, which is its boot (from
         * its process start until it answered {@code initialize}, which Editora wrote as the process started), its
         * answer to {@code session/new}, and its first chunk. NaN when not known.
         */
        double editora() {
            double agentOwn = (at("initialize.answered") - process)
                    + (at("session/new.answered") - at("session/new"))
                    + (at("first_chunk") - at("session/prompt"));
            return token - agentOwn;
        }
    }

    /**
     * The ADE's New session, timed to the agent's first streamed token (H3 of {@code docs/ade-harness-wants.md}). The
     * project is a Git repository of {@link #src}'s files (some 2,800, 43 MB), trusted, so the session is offered
     * Editora's tools as a user's is. A first session, cold (classes loading, the catalog's first write), is reported
     * alone; then {@code sessions} sessions in a new worktree (New session's default in a Git project) and
     * {@code sessions} in the project folder, alternating. Each prompt asks {@link StreamAgent} for three chunks.
     *
     * <p>Phases, from the New session command: the command's own FX work; the chat shown (in a worktree, once Git made
     * it); the agent process started (as Editora tracks it); the agent heard {@code initialize},
     * {@code session/new} and {@code session/prompt} (its clock, the same machine's); the session ready (its id
     * adopted); the first reply chunk in the transcript.
     *
     * <p>{@code -Dprobe.realClaude=true} runs the real {@code claude} program instead, as the Claude Code CLI agent: it
     * is paid, so never by default, and {@code ade-start 1} is enough (three short turns). Its process starts after
     * {@code claude auth status}, which Editora runs first; what the agent heard when is not known.
     * {@code -Dprobe.claude=PROGRAM} names the program.
     */
    static void adeStart(int sessions) throws Exception {
        Object found;
        try {
            found = FxTestSupport.field(fx, "windowManager");
        } catch (RuntimeException e) {
            found = null; // a fixture older than its window manager
        }
        Object windows = found;
        if (windows == null || !hasMethod(windows.getClass(), "openAde", Path.class)) {
            out("[ade-start] this build has no ADE window: nothing to measure");
            return;
        }
        int n = Math.max(1, Math.min(sessions, 6)); // the worktrees stay under a project's cap (15)
        boolean cli = Boolean.getBoolean("probe.realClaude");
        String key = cli ? "ade_start_cli." : "ade_start.";
        Path project = adeProject();
        Object trust = FxTestSupport.call(FxTestSupport.field(fx, "shared"), "getTrustStore", new Class<?>[] {});
        FxTestSupport.call(trust, "trust", new Class<?>[] {Path.class}, project);
        FxTestSupport.runOnFx(() -> FxTestSupport.call(windows, "openAde", new Class<?>[] {Path.class}, project));
        Object adeSessions = until(
                () -> FxTestSupport.callOnFx(() -> {
                    Object ade = FxTestSupport.call(windows, "ade", new Class<?>[] {});
                    if (ade == null || !(Boolean) FxTestSupport.call(ade, "isBuilt", new Class<?>[] {})) {
                        return null;
                    }
                    Object c = FxTestSupport.call(ade, "content", new Class<?>[] {});
                    return c != null
                                    && c.getClass().getSimpleName().equals("AdeSessions")
                                    && FxTestSupport.call(c, "catalog", new Class<?>[] {}) != null
                            ? c
                            : null;
                }),
                "the ADE window built and read its session list",
                60_000);
        Object registry = FxTestSupport.callOnFx(() -> FxTestSupport.call(
                FxTestSupport.call(windows, "ade", new Class<?>[] {}), "registry", new Class<?>[] {}));
        Class<?> defClass = Class.forName("com.editora.agent.AcpAgentRegistry$AgentDef");
        String defName = cli ? "CLAUDE_CLI" : "CLAUDE";
        Object def = java.util.Arrays.stream(defClass.getEnumConstants())
                .filter(e -> ((Enum<?>) e).name().equals(defName))
                .findFirst()
                .orElseThrow();
        out("[ade-start] agent %s, %d sessions in a worktree and %d in the folder after a cold one",
                cli ? "the real claude program (paid)" : "StreamAgent (no model)", n, n);
        settle(2000); // the window's own startup work
        AdeRun cold = adeSession(adeSessions, registry, project, defClass, def, false, adePrompt(cli, 0));
        adeReport("cold, folder", cold);
        settle(1000);
        List<AdeRun> folder = new ArrayList<>();
        List<AdeRun> tree = new ArrayList<>();
        Sampler s = new Sampler();
        s.start();
        for (int i = 1; i <= n; i++) {
            AdeRun t = adeSession(adeSessions, registry, project, defClass, def, true, adePrompt(cli, 2 * i - 1));
            adeReport("worktree " + i, t);
            tree.add(t);
            settle(1000);
            AdeRun f = adeSession(adeSessions, registry, project, defClass, def, false, adePrompt(cli, 2 * i));
            adeReport("folder " + i, f);
            folder.add(f);
            settle(1000);
        }
        s.stop();
        double fxPerSession = s.busyMs() / (2 * n);
        out("[ade-start] FX busy %.1f ms a session (the start, its turn, and a second after), longest stall %.1f ms",
                fxPerSession, s.longestMs());
        metric(key + "cold_first_token_ms", cold.token());
        metric(key + "fx_start_ms", median(folder.stream().map(AdeRun::fx).toList()));
        metric(key + "process_ms", median(folder.stream().map(AdeRun::process).toList()));
        metric(key + "ready_ms", median(folder.stream().map(AdeRun::ready).toList()));
        metric(key + "first_token_ms", median(folder.stream().map(AdeRun::token).toList()));
        if (!cli) {
            metric(key + "editora_ms", median(folder.stream().map(AdeRun::editora).toList()));
        }
        metric(key + "worktree_shown_ms", median(tree.stream().map(AdeRun::shown).toList()));
        metric(key + "worktree_first_token_ms", median(tree.stream().map(AdeRun::token).toList()));
        metric(key + "fx_ms_per_session", fxPerSession);
        s.report("[ade-start]", 2 * n);
        deleteTree(project.getParent()); // the project and its worktrees: some 200 MB a run
    }

    /** Deletes {@code dir} and everything in it, as far as it can. */
    static void deleteTree(Path dir) {
        try (var st = Files.walk(dir)) {
            st.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        } catch (Exception e) {
            out("could not delete %s: %s", dir, e);
        }
    }

    static String adePrompt(boolean cli, int i) {
        return cli ? "Reply with the single word: ok" : "Probe session " + i + " 3";
    }

    static void adeReport(String label, AdeRun r) {
        out("[ade-start] %s: command %.1f ms on FX, shown %.1f, process %.1f, agent JVM %.1f main %.1f,"
                        + " initialize heard %.1f answered %.1f, session/new heard %.1f answered %.1f, ready %.1f,"
                        + " prompt heard %.1f, first chunk sent %.1f, first token %.1f ms; Editora's share %.1f ms",
                label, r.fx(), r.shown(), r.process(), r.at("jvm"), r.at("main"), r.at("initialize"),
                r.at("initialize.answered"),
                r.at("session/new"), r.at("session/new.answered"), r.ready(), r.at("session/prompt"),
                r.at("first_chunk"), r.token(), r.editora());
    }

    /** Starts one ADE session as New session's Start does, and times it to its first token and the end of its turn. */
    static AdeRun adeSession(
            Object sessions,
            Object registry,
            Path project,
            Class<?> defClass,
            Object def,
            boolean worktree,
            String prompt)
            throws Exception {
        Class<?> requestClass = Class.forName("com.editora.ui.AdeNewSessionDialog$Request");
        java.lang.reflect.Constructor<?> make =
                requestClass.getDeclaredConstructor(Path.class, defClass, String.class, boolean.class, String.class);
        make.setAccessible(true);
        Object request = make.newInstance(project, def, prompt, worktree, "");
        java.lang.reflect.Field ask = sessions.getClass().getDeclaredField("askNewSession");
        ask.setAccessible(true);
        ask.set(sessions, (java.util.function.Function<Object, java.util.Optional<Object>>)
                folders -> java.util.Optional.of(request));
        Class<?> viewClass = Class.forName("com.editora.session.TranscriptView");
        Object before = FxTestSupport.callOnFx(() -> FxTestSupport.call(sessions, "shownId", new Class<?>[] {}));
        java.util.concurrent.atomic.AtomicLong token = new java.util.concurrent.atomic.AtomicLong();
        java.util.concurrent.atomic.AtomicBoolean attached = new java.util.concurrent.atomic.AtomicBoolean();
        java.util.concurrent.atomic.AtomicBoolean early = new java.util.concurrent.atomic.AtomicBoolean();
        Object view = java.lang.reflect.Proxy.newProxyInstance(
                viewClass.getClassLoader(), new Class<?>[] {viewClass}, (self, m, a) -> switch (m.getName()) {
                    case "apply" -> {
                        if (a[0].getClass().getSimpleName().equals("AgentText")) {
                            if (attached.get()) {
                                token.compareAndSet(0, System.nanoTime());
                            } else {
                                early.set(true);
                            }
                        }
                        yield null;
                    }
                    case "equals" -> self == a[0];
                    case "hashCode" -> System.identityHashCode(self);
                    default -> "probe-first-token-view";
                });
        // The agent's process, as Editora tracks it once started (ProcessRegistry): looked for every 0.25 ms.
        java.util.Set<Process> running = new java.util.HashSet<>(agentProcesses());
        java.util.concurrent.atomic.AtomicLong spawned = new java.util.concurrent.atomic.AtomicLong();
        Thread watch = new Thread(
                () -> {
                    try {
                        while (spawned.get() == 0 && !Thread.currentThread().isInterrupted()) {
                            for (Process p : agentProcesses()) {
                                if (!running.contains(p)) {
                                    spawned.compareAndSet(0, System.nanoTime());
                                }
                            }
                            java.util.concurrent.locks.LockSupport.parkNanos(250_000);
                        }
                    } catch (Exception e) {
                        out("[ade-start] the process watch failed: %s", e);
                    }
                },
                "probe-ade-process");
        watch.setDaemon(true);
        long deadline = System.currentTimeMillis() + 180_000;
        watch.start();
        long t0 = System.nanoTime();
        java.time.Instant w0 = java.time.Instant.now();
        FxTestSupport.runOnFx(
                () -> FxTestSupport.call(registry, "run", new Class<?>[] {String.class}, "agent.newSession"));
        double fxMs = (System.nanoTime() - t0) / 1e6;
        // The chat shows at once in the project folder, and once Git made it in a worktree.
        Object[] transcript = new Object[1];
        Object session = null;
        while (session == null) {
            session = FxTestSupport.callOnFx(() -> {
                Object id = FxTestSupport.call(sessions, "shownId", new Class<?>[] {});
                if (id == null || id.equals(before)) {
                    return null;
                }
                Object chat = FxTestSupport.call(sessions, "chat", new Class<?>[] {String.class}, id);
                Object own = chat == null ? null : FxTestSupport.field(chat, "session");
                if (own == null) {
                    return null;
                }
                transcript[0] = FxTestSupport.call(own, "transcript", new Class<?>[] {});
                FxTestSupport.call(transcript[0], "attach", new Class<?>[] {viewClass}, view);
                attached.set(true);
                return own;
            });
            if (session == null) {
                ensureBefore(deadline, "the new chat to show (" + (worktree ? "in a worktree" : "in the folder") + ")");
                java.util.concurrent.locks.LockSupport.parkNanos(2_000_000);
            }
        }
        double shown = (System.nanoTime() - t0) / 1e6;
        if (early.get()) {
            throw new IllegalStateException(
                    "the reply had started before the chat showed: the first token is not timed");
        }
        java.lang.reflect.Field sessionId = session.getClass().getDeclaredField("sessionId");
        sessionId.setAccessible(true);
        while (sessionId.get(session) == null) {
            ensureBefore(deadline, "the agent session to start (see the agent's stderr)");
            java.util.concurrent.locks.LockSupport.parkNanos(250_000);
        }
        double ready = (System.nanoTime() - t0) / 1e6;
        while (token.get() == 0) {
            ensureBefore(deadline, "the agent's first reply chunk");
            java.util.concurrent.locks.LockSupport.parkNanos(250_000);
        }
        double first = (token.get() - t0) / 1e6;
        watch.interrupt();
        double process = spawned.get() == 0 ? Double.NaN : (spawned.get() - t0) / 1e6;
        while (FxTestSupport.callOnFx(() -> (Boolean) FxTestSupport.call(transcript[0], "busy", new Class<?>[] {}))) {
            ensureBefore(deadline, "the turn to end");
            Thread.sleep(10);
        }
        FxTestSupport.runOnFx(() -> FxTestSupport.call(transcript[0], "detach", new Class<?>[] {viewClass}, view));
        Map<String, Double> heard = agentHeard(String.valueOf(sessionId.get(session)), w0);
        return new AdeRun(fxMs, shown, process, ready, first, heard);
    }

    /**
     * When {@link StreamAgent} session {@code agentSessionId} heard what, in ms from {@code w0}: empty for another
     * agent.
     */
    static Map<String, Double> agentHeard(String agentSessionId, java.time.Instant w0) throws Exception {
        Map<String, Double> heard = new HashMap<>();
        if (adeTimes == null || !agentSessionId.startsWith("probe-")) {
            return heard;
        }
        Path file = adeTimes.resolve(agentSessionId + ".txt");
        long end = System.currentTimeMillis() + 5_000;
        while (!Files.exists(file) && System.currentTimeMillis() < end) {
            Thread.sleep(10);
        }
        long w0Us = w0.getEpochSecond() * 1_000_000 + w0.getNano() / 1000;
        for (String line : Files.readAllLines(file)) {
            String[] kv = line.split(" ");
            heard.put(kv[0], (Long.parseLong(kv[1]) - w0Us) / 1000.0);
        }
        return heard;
    }

    static java.lang.reflect.Method tracked;
    static java.lang.reflect.Method trackedProcess;
    static java.lang.reflect.Method trackedLabel;
    static java.lang.reflect.Method labelKind;

    /** The agents' programs Editora runs now ({@code ProcessRegistry.tracked()}, labelled {@code AGENT}). */
    static List<Process> agentProcesses() throws Exception {
        if (tracked == null) {
            Class<?> t = Class.forName("com.editora.process.ProcessRegistry$Tracked");
            trackedProcess = t.getMethod("process");
            trackedLabel = t.getMethod("label");
            labelKind = Class.forName("com.editora.process.ProcessLabel").getMethod("kind");
            tracked = Class.forName("com.editora.process.ProcessRegistry").getMethod("tracked");
        }
        List<Process> out = new ArrayList<>();
        for (Object t : (List<?>) tracked.invoke(null)) {
            if (String.valueOf(labelKind.invoke(trackedLabel.invoke(t))).equals("AGENT")) {
                out.add((Process) trackedProcess.invoke(t));
            }
        }
        return out;
    }

    /** A Git repository of {@link #src}'s files, committed: the project the ADE sessions start in. */
    static Path adeProject() throws Exception {
        long t0 = System.nanoTime();
        Path project = work("ade").resolve("project");
        Path into = project.resolve("src");
        long files = 0;
        try (var st = Files.walk(src)) {
            for (Path p : (Iterable<Path>) st::iterator) {
                Path dst = into.resolve(src.relativize(p).toString());
                if (Files.isDirectory(p)) {
                    Files.createDirectories(dst);
                } else {
                    Files.copy(p, dst);
                    files++;
                }
            }
        }
        git(project, "init", "-q");
        git(project, "add", "-A");
        git(project, "-c", "user.name=Editora probe", "-c", "user.email=probe@localhost", "-c", "commit.gpgsign=false",
                "-c", "core.hooksPath=.no-hooks", "commit", "-q", "-m", "The probe's project");
        out("[ade-start] project: %d files committed in %s (%d ms)", files, project,
                (System.nanoTime() - t0) / 1_000_000);
        return project;
    }

    static void git(Path dir, String... args) throws Exception {
        List<String> cmd = new ArrayList<>(List.of("git"));
        cmd.addAll(List.of(args));
        Process p = new ProcessBuilder(cmd)
                .directory(dir.toFile())
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .start();
        if (p.waitFor() != 0) {
            throw new IllegalStateException("git " + String.join(" ", args) + " failed in " + dir);
        }
    }

    /** Whether {@code c} or a superclass declares {@code name(params)}. */
    static boolean hasMethod(Class<?> c, String name, Class<?>... params) {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            try {
                k.getDeclaredMethod(name, params);
                return true;
            } catch (NoSuchMethodException e) {
                // the superclass
            }
        }
        return false;
    }

    /** Polls {@code value} every 20 ms until it is not null; fails after {@code timeoutMs}. */
    static <T> T until(java.util.concurrent.Callable<T> value, String what, long timeoutMs) throws Exception {
        long end = System.currentTimeMillis() + timeoutMs;
        while (true) {
            T v = value.call();
            if (v != null) {
                return v;
            }
            ensureBefore(end, what);
            Thread.sleep(20);
        }
    }

    static void ensureBefore(long deadline, String what) {
        if (System.currentTimeMillis() > deadline) {
            throw new IllegalStateException("timed out waiting for " + what);
        }
    }

    /** The live heap of a window that has just started, with nothing open: what the IDE holds at rest. */
    static void heap() throws Exception {
        settle(8000); // the startup work queued behind the first paint
        double mb = liveMb();
        out("[heap] live heap after start %.1f MB, %d threads", mb, Thread.activeCount());
        metric("heap.live_after_start_mb", mb);
        threads("[heap]");
    }

    static void memory(int tabs) throws Exception {
        double empty = liveMb();
        out("[memory] baseline (empty window): live heap %.1f MB, threads=%d", empty, Thread.activeCount());
        metric("memory.empty_window_heap_mb", empty);
        threads("[memory baseline]");
        Path dir = work("tabs");
        List<Path> files = new ArrayList<>();
        long bytes = 0;
        for (Path p : mediumSources(tabs)) {
            Path dst = dir.resolve(p.getFileName());
            Files.copy(p, dst);
            files.add(dst);
            bytes += Files.size(dst);
        }
        out("[memory] %d files, %.1f KB mean", files.size(), bytes / 1024.0 / files.size());
        double prevLive = empty;
        for (int cycle = 1; cycle <= 3; cycle++) {
            List<WeakReference<EditorBuffer>> refs = new ArrayList<>();
            Sampler s = new Sampler();
            s.start();
            long t0 = System.nanoTime();
            for (Path f : files) {
                openPath(f);
                waitLoaded();
                refs.add(new WeakReference<>(active()));
            }
            long openMs = (System.nanoTime() - t0) / 1_000_000;
            settle(4000);
            s.stop();
            double live = liveMb();
            int nodes = FxTestSupport.callOnFx(() -> countNodes(tabPane().getScene().getRoot()));
            out("[memory] cycle %d: %d tabs open in %d ms (FX busy %.0f ms, %.1f ms/tab); live heap %.1f MB (+%.2f MB/tab); threads=%d; nodes=%d",
                    cycle, files.size(), openMs, s.busyMs(), s.busyMs() / files.size(), live,
                    (live - prevLive) / files.size(), Thread.activeCount(), nodes);
            if (cycle == 1) {
                metric("memory.heap_mb_per_tab", (live - prevLive) / files.size());
                metric("memory.open_fx_ms_per_tab", s.busyMs() / files.size());
                metric("memory.open_wall_ms_per_tab", openMs / (double) files.size());
                metric("memory.threads_with_tabs", Thread.activeCount());
                metric("memory.scene_nodes_with_tabs", nodes);
                s.report("[open-tabs]", files.size());
                threads("[memory " + files.size() + " tabs]");
                Sampler sw = new Sampler();
                sw.start();
                int n = files.size();
                for (int i = 0; i < 2 * n; i++) {
                    int idx = i % n;
                    Platform.runLater(() -> tabPane().getSelectionModel().select(idx));
                    Thread.sleep(200);
                }
                sw.stop();
                out("[memory] tab switch: FX busy %.1f ms/switch", sw.busyMs() / (2 * n));
                metric("memory.tab_switch_fx_ms", sw.busyMs() / (2 * n));
                sw.report("[tab-switch]", 2 * n);
            }
            boolean ran = runCommand("buffer.closeAll");
            settle(3500);
            double after = liveMb();
            long alive = refs.stream().filter(r -> r.get() != null).count();
            out("[memory] cycle %d closed (ran=%s): tabs left=%d; live heap %.1f MB; EditorBuffers still reachable %d/%d; threads=%d; pulse receivers=%d",
                    cycle, ran, FxTestSupport.callOnFx(() -> tabPane().getTabs().size()), after, alive, refs.size(),
                    Thread.activeCount(), pulseReceiverCount());
            if (cycle == 3) {
                metric("memory.heap_after_3_cycles_mb", after);
                metric("memory.buffers_reachable_after_close", alive);
            }
            prevLive = after;
        }
        threads("[memory end]");
    }

    static void open(double mb) throws Exception {
        String k = "open-" + fmt(mb) + "mb";
        String unit = Files.readString(fixture);
        long target = (long) (mb * 1024 * 1024);
        Path f = work("open").resolve("Big.java");
        try (var w = Files.newBufferedWriter(f, StandardCharsets.UTF_8)) {
            long n = 0;
            while (n < target) {
                String chunk = n + unit.length() <= target ? unit : unit.substring(0, (int) (target - n));
                w.write(chunk);
                n += chunk.length();
            }
        }
        double base = liveMb();
        Sampler s = new Sampler();
        long[] peak = {0};
        Thread peakT = new Thread(() -> {
            while (!Thread.currentThread().isInterrupted()) {
                peak[0] = Math.max(peak[0], ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed());
                try {
                    Thread.sleep(5);
                } catch (InterruptedException e) {
                    return;
                }
            }
        });
        peakT.setDaemon(true);
        peakT.start();
        s.start();
        long t0 = System.nanoTime();
        openPath(f);
        waitLoaded();
        long loadedMs = (System.nanoTime() - t0) / 1_000_000;
        FxTestSupport.runOnFx(() -> {}); // FX thread reachable again
        long respMs = (System.nanoTime() - t0) / 1_000_000;
        long cpu0 = cpu();
        settle(6000);
        s.stop();
        peakT.interrupt();
        EditorBuffer b = active();
        double live = liveMb();
        boolean editable = FxTestSupport.callOnFx(() -> b.getFocusedArea().isEditable());
        double postCpu = (cpu() - cpu0) / 1e6;
        out("[open %.1f MB] loaded in %d ms (FX responsive at %d ms); FX busy %.0f ms; longest FX stall %.0f ms; peak heap used %.0f MB; live after %.0f MB (+%.0f MB = %.1fx file); large=%s editable=%s lines=%d; post-load CPU %.0f ms",
                mb, loadedMs, respMs, s.busyMs(), s.longestMs(), peak[0] / 1048576.0, live, live - base,
                (live - base) / mb, b.isLargeFile(), editable,
                FxTestSupport.callOnFx(() -> b.getFocusedArea().getParagraphs().size()), postCpu);
        metric(k + ".loaded_ms", loadedMs);
        metric(k + ".fx_busy_ms", s.busyMs());
        metric(k + ".longest_stall_ms", s.longestMs());
        metric(k + ".peak_heap_mb", peak[0] / 1048576.0);
        metric(k + ".retained_heap_mb", Math.max(0, live - base));
        metric(k + ".post_load_cpu_ms", postCpu);
        s.report("[open " + mb + "]", 1);
        if (editable) { // a few keystrokes in the middle of the big file
            FxTestSupport.runOnFx(() -> {
                CodeArea a = b.getFocusedArea();
                a.requestFocus();
                a.moveTo(a.getParagraphs().size() / 2, 0);
                a.requestFollowCaret();
            });
            settle(1500);
            Sampler ks = new Sampler();
            ks.start();
            for (int i = 0; i < 40; i++) {
                Platform.runLater(() -> fireRaw(b.getFocusedArea(), 'q'));
                Thread.sleep(100);
            }
            Thread.sleep(1500);
            ks.stop();
            out("[open %.1f MB] typing: FX busy %.2f ms/key, longest stall %.0f ms", mb, ks.busyMs() / 40, ks.longestMs());
            metric(k + ".typing_fx_ms_per_key", ks.busyMs() / 40);
            ks.report("[bigtype " + mb + "]", 40);
        }
        Files.deleteIfExists(f);
    }

    // ---------------------------------------------------------------- diagnostics (not part of the A/B)

    static Map<String, long[]> histogram() throws Exception {
        String txt = (String) ManagementFactory.getPlatformMBeanServer().invoke(
                new javax.management.ObjectName("com.sun.management:type=DiagnosticCommand"),
                "gcClassHistogram", new Object[] {null}, new String[] {String[].class.getName()});
        Map<String, long[]> m = new HashMap<>();
        for (String line : txt.split("\n")) {
            String[] f = line.trim().split("\\s+");
            if (f.length >= 4 && f[0].endsWith(":")) {
                m.put(f[3], new long[] {Long.parseLong(f[1]), Long.parseLong(f[2])});
            }
        }
        return m;
    }

    /** Which classes each open tab's heap goes to: opens TABS files twice, diffing a class histogram on round 2. */
    static void histo(int tabs) throws Exception {
        List<Path> sources = mediumSources(tabs);
        Path dir = work("histo");
        for (int round = 0; round < 2; round++) { // round 0 warms one-off caches into the baseline
            Map<String, long[]> before = round == 1 ? histogram() : Map.of();
            for (Path p : sources) {
                Path dst = dir.resolve(p.getFileName());
                if (!Files.exists(dst)) {
                    Files.copy(p, dst);
                }
                openPath(dst);
                waitLoaded();
            }
            settle(5000);
            if (round == 1) {
                Map<String, long[]> after = histogram();
                List<Object[]> rows = new ArrayList<>();
                long total = 0;
                for (var e : after.entrySet()) {
                    long[] b = before.getOrDefault(e.getKey(), new long[] {0, 0});
                    long db = e.getValue()[1] - b[1];
                    total += db;
                    rows.add(new Object[] {e.getKey(), e.getValue()[0] - b[0], db});
                }
                rows.sort((x, y) -> Long.compare((Long) y[2], (Long) x[2]));
                out("[histo] %d tabs: +%.1f MB total, %.2f MB/tab", tabs, total / 1048576.0, total / 1048576.0 / tabs);
                for (int i = 0; i < Math.min(45, rows.size()); i++) {
                    Object[] r = rows.get(i);
                    out("    %9.1f KB/tab  %8d inst/tab  %s", (Long) r[2] / 1024.0 / tabs, (Long) r[1] / tabs, r[0]);
                }
            } else {
                runCommand("buffer.closeAll");
                settle(3000);
            }
        }
    }

    /** Every Canvas in the window with its retained texture size (canvases hold GPU textures; see performance.md). */
    static void canvases(int tabs) throws Exception {
        Path dir = work("canv");
        for (Path p : mediumSources(tabs)) {
            Path dst = dir.resolve(p.getFileName());
            if (!Files.exists(dst)) {
                Files.copy(p, dst);
            }
            openPath(dst);
            waitLoaded();
        }
        settle(5000);
        FxTestSupport.runOnFx(() -> {
            Map<String, long[]> agg = new java.util.TreeMap<>();
            java.util.ArrayDeque<javafx.scene.Node> q = new java.util.ArrayDeque<>();
            q.add(tabPane().getScene().getRoot());
            for (Tab t : tabPane().getTabs()) {
                if (t.getContent() != null) {
                    q.add(t.getContent());
                }
            }
            java.util.Set<javafx.scene.Node> seen =
                    java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            while (!q.isEmpty()) {
                javafx.scene.Node n = q.poll();
                if (!seen.add(n)) {
                    continue;
                }
                if (n instanceof javafx.scene.Parent par) {
                    q.addAll(par.getChildrenUnmodifiable());
                }
                if (n instanceof javafx.scene.canvas.Canvas c) {
                    long texPx = canvasTexturePixels(c);
                    StringBuilder path = new StringBuilder();
                    javafx.scene.Node a = c;
                    for (int d = 0; a != null && d < 3; d++, a = a.getParent()) {
                        path.append(a.getClass().getSimpleName()).append('<');
                    }
                    String key = path + String.format(" size=%.0fx%.0f vis=%b", c.getWidth(), c.getHeight(), c.isVisible())
                            + (texPx > 0 ? " TEX" : "");
                    long[] v = agg.computeIfAbsent(key, x -> new long[2]);
                    v[0]++;
                    v[1] += texPx * 4;
                }
            }
            agg.forEach((key, v) -> out("[canv] %4dx  tex %8.1f MB  %s", v[0], v[1] / 1048576.0, key));
        });
    }

    static long canvasTexturePixels(javafx.scene.canvas.Canvas c) {
        try {
            java.lang.reflect.Field pf = javafx.scene.Node.class.getDeclaredField("peer");
            pf.setAccessible(true);
            Object ng = pf.get(c);
            if (ng == null) {
                return 0;
            }
            java.lang.reflect.Field cvf = ng.getClass().getDeclaredField("cv");
            cvf.setAccessible(true);
            Object rb = cvf.get(ng);
            if (rb == null) {
                return 0;
            }
            java.lang.reflect.Field tf = rb.getClass().getDeclaredField("tex");
            tf.setAccessible(true);
            Object tex = tf.get(rb);
            if (tex == null) {
                return 0;
            }
            int w = (int) tex.getClass().getMethod("getPhysicalWidth").invoke(tex);
            int h = (int) tex.getClass().getMethod("getPhysicalHeight").invoke(tex);
            return (long) w * h;
        } catch (Throwable e) {
            out("[canv] reflect fail %s", e);
            return 0;
        }
    }

    /** A console built the way RunPanel builds its output area: a plain CodeArea, append + head trim. */
    static void console() throws Exception {
        CodeArea a = FxTestSupport.callOnFx(() -> {
            CodeArea area = new CodeArea();
            area.setEditable(false);
            return area;
        });
        double base = liveMb();
        String line = "2026-10-05 21:00:00.000 INFO  [worker-1] com.example.Service - handled request id=123456 in 12 ms\n";
        int total = 0;
        for (int round = 1; round <= 4; round++) {
            for (int k = 0; k < 100; k++) {
                FxTestSupport.runOnFx(() -> {
                    for (int i = 0; i < 500; i++) {
                        a.appendText(line);
                        int over = a.getLength() - 200_000;
                        if (over > 0) {
                            a.deleteText(0, over);
                        }
                    }
                });
            }
            total += 50_000;
            out("[console] %d lines appended (%.1f MB of text): area holds %d chars; live heap +%.1f MB; undo available=%s",
                    total, total * (double) line.length() / 1048576, FxTestSupport.callOnFx(a::getLength),
                    liveMb() - base, FxTestSupport.callOnFx(a::isUndoAvailable));
        }
    }

    // ---------------------------------------------------------------- helpers

    /** {@code lines} lines of real Java, repeating {@link #fixture} (the same text on both sides of an A/B). */
    static String javaText(int lines) throws Exception {
        List<String> unit = Files.readAllLines(fixture);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines; i++) {
            sb.append(unit.get(i % unit.size())).append('\n');
        }
        return sb.toString();
    }

    /** The first {@code n} (sorted) source files of 20–60 KB under {@link #src}. */
    static List<Path> mediumSources(int n) throws Exception {
        try (var st = Files.walk(src)) {
            return st.filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> p.toFile().length() > 20_000 && p.toFile().length() < 60_000)
                    .sorted()
                    .limit(n)
                    .toList();
        }
    }

    static EditorBuffer openJava(int lines) throws Exception {
        String text = javaText(lines);
        Path f = work("doc").resolve("Sample" + lines + ".java");
        Files.writeString(f, text);
        long t0 = System.nanoTime();
        openPath(f);
        waitLoaded();
        out("opened %d lines (%d KB) in %d ms", lines, text.length() / 1024, (System.nanoTime() - t0) / 1_000_000);
        settle(4000);
        return active();
    }

    /** Opens a file as File ▸ Open does: {@code fileWorkflows.openPath}, or the controller's own in older builds. */
    static void openPath(Path f) throws Exception {
        FxTestSupport.runOnFx(() -> {
            Object target = fx.controller;
            try {
                Object fw = FxTestSupport.field(fx.controller, "fileWorkflows");
                if (fw != null) {
                    target = fw;
                }
            } catch (RuntimeException e) {
                // no FileWorkflows in this build
            }
            FxTestSupport.call(target, "openPath", new Class<?>[] {Path.class}, f);
        });
    }

    static boolean runCommand(String id) throws Exception {
        return FxTestSupport.callOnFx(() -> (Boolean) FxTestSupport.call(
                FxTestSupport.field(fx.controller, "registry"), "run", new Class<?>[] {String.class}, id));
    }

    /** Calls a one-boolean setter if this build has it; a toggle that is missing is reported, not fatal. */
    static void invokeOptional(Object target, String method, boolean value) {
        try {
            target.getClass().getMethod(method, boolean.class).invoke(target, value);
        } catch (ReflectiveOperationException e) {
            out("(%s not in this build: %s)", method, e);
        }
    }

    static Path workRoot() throws Exception {
        return Files.createDirectories(Path.of(System.getProperty("probe.work", System.getProperty("java.io.tmpdir"))));
    }

    static Path work(String name) throws Exception {
        return Files.createTempDirectory(workRoot(), name);
    }

    static EditorBuffer active() throws Exception {
        return FxTestSupport.callOnFx(
                () -> (EditorBuffer) FxTestSupport.call(fx.controller, "activeBuffer", new Class<?>[] {}));
    }

    static TabPane tabPane() {
        return FxTestSupport.field(fx.controller, "tabPane");
    }

    static void waitLoaded() throws Exception {
        long end = System.currentTimeMillis() + 120_000;
        while (System.currentTimeMillis() < end) {
            boolean done = FxTestSupport.callOnFx(() -> {
                EditorBuffer b = (EditorBuffer) FxTestSupport.call(fx.controller, "activeBuffer", new Class<?>[] {});
                return b != null && !b.isLoading() && b.getFocusedArea().getLength() > 0;
            });
            if (done) {
                return;
            }
            Thread.sleep(5);
        }
        throw new IllegalStateException("load timed out");
    }

    static void settle(long ms) throws Exception {
        Thread.sleep(ms);
        FxTestSupport.runOnFx(() -> {});
    }

    static double fire(EditorBuffer b, char ch) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            long t0 = System.nanoTime();
            fireRaw(b.getFocusedArea(), ch);
            return (System.nanoTime() - t0) / 1000.0;
        });
    }

    static void fireRaw(CodeArea area, char ch) {
        javafx.event.Event.fireEvent(
                area, new KeyEvent(KeyEvent.KEY_TYPED, String.valueOf(ch), "", null, false, false, false, false));
    }

    static AtomicInteger pulseCounter() throws Exception {
        AtomicInteger n = new AtomicInteger();
        FxTestSupport.runOnFx(() -> tabPane().getScene().addPostLayoutPulseListener(n::incrementAndGet));
        return n;
    }

    /** Frames the scene actually rendered (the render pass, not just pulses), via JavaFX's PerformanceTracker. */
    static AtomicInteger frameCounter() throws Exception {
        AtomicInteger n = new AtomicInteger();
        FxTestSupport.runOnFx(() -> com.sun.javafx.perf.PerformanceTracker.getSceneTracker(tabPane().getScene())
                .setOnRenderedFrameTask(n::incrementAndGet));
        return n;
    }

    static int countNodes(javafx.scene.Node n) {
        int c = 1;
        if (n instanceof javafx.scene.Parent p) {
            for (javafx.scene.Node k : p.getChildrenUnmodifiable()) {
                c += countNodes(k);
            }
        }
        return c;
    }

    static long cpu() {
        return ((com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean())
                .getProcessCpuTime();
    }

    static long fxAllocated() {
        return ((com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean())
                .getThreadAllocatedBytes(fxThread.threadId());
    }

    static double liveMb() throws Exception {
        for (int i = 0; i < 3; i++) {
            System.gc();
            Thread.sleep(150);
        }
        return ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed() / 1048576.0;
    }

    static void threads(String label) {
        Map<String, Integer> byName = new HashMap<>();
        int platform = 0;
        for (Thread t : Thread.getAllStackTraces().keySet()) {
            platform++;
            byName.merge(t.getName().replaceAll("[-#@ ]?\\d+$", "").replaceAll("\\d+", "N"), 1, Integer::sum);
        }
        StringBuilder sb = new StringBuilder();
        byName.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry::getKey))
                .forEach(e -> sb.append(e.getKey()).append('×').append(e.getValue()).append("  "));
        out("%s platform threads=%d: %s", label, platform, sb);
    }

    static int pulseReceiverCount() {
        try {
            Object tk = Class.forName("com.sun.javafx.tk.Toolkit").getMethod("getToolkit").invoke(null);
            Object primary = tk.getClass().getMethod("getPrimaryTimer").invoke(tk);
            Class<?> c = primary.getClass();
            while (c != null && !c.getName().endsWith("AbstractPrimaryTimer")) {
                c = c.getSuperclass();
            }
            if (c == null) {
                return -1;
            }
            java.lang.reflect.Field n = c.getDeclaredField("receiversLength");
            n.setAccessible(true);
            return (int) n.get(primary);
        } catch (Throwable t) {
            return -1;
        }
    }

    /** Prints a distribution and returns its median. */
    static double dist(String label, List<Double> v) {
        List<Double> s = new ArrayList<>(v);
        s.sort(Double::compareTo);
        out("%s n=%d median=%.0f p90=%.0f p99=%.0f max=%.0f", label, s.size(), s.get(s.size() / 2),
                s.get((int) (s.size() * 0.90)), s.get((int) (s.size() * 0.99)), s.get(s.size() - 1));
        return s.get(s.size() / 2);
    }

    static double median(List<Double> v) {
        List<Double> s = new ArrayList<>(v);
        s.sort(Double::compareTo);
        return s.get(s.size() / 2);
    }

    static String fmt(double d) {
        return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d);
    }

    static void out(String fmt, Object... a) {
        System.out.println("PROBE " + String.format(fmt, a));
    }

    /** One number for scripts/perf-ab.sh to compare; lower is better for every metric. */
    static void metric(String key, double value) {
        System.out.println("METRIC " + key + " " + String.format(java.util.Locale.ROOT, "%.4f", value));
    }

    /** Samples the FX thread's stack on a fixed cadence and attributes busy time. */
    static final class Sampler {
        private final Map<String, Integer> deepest = new HashMap<>();
        private final Map<String, Integer> outer = new HashMap<>();
        private final Map<String, Integer> folded = new HashMap<>();
        private volatile boolean run = true;
        private Thread t;
        private long busyNanos;
        private long longestNanos;
        private int over16;
        private int over50;
        private int over100;

        void start() {
            t = new Thread(() -> {
                long last = System.nanoTime();
                long stretch = 0;
                while (run) {
                    StackTraceElement[] st = fxThread.getStackTrace();
                    Thread.State state = fxThread.getState();
                    long now = System.nanoTime();
                    long dt = now - last;
                    last = now;
                    if (busy(st, state)) {
                        busyNanos += dt;
                        stretch += dt;
                        String[] k = attribute(st);
                        deepest.merge(k[0], (int) (dt / 1000), Integer::sum);
                        outer.merge(k[1], (int) (dt / 1000), Integer::sum);
                        folded.merge(fold(st), (int) (dt / 1000), Integer::sum);
                    } else {
                        closeStretch(stretch);
                        stretch = 0;
                    }
                    java.util.concurrent.locks.LockSupport.parkNanos(500_000);
                }
                closeStretch(stretch);
            }, "probe-sampler");
            t.setDaemon(true);
            t.start();
        }

        private void closeStretch(long stretch) {
            if (stretch == 0) {
                return;
            }
            longestNanos = Math.max(longestNanos, stretch);
            if (stretch > 16_000_000) {
                over16++;
            }
            if (stretch > 50_000_000) {
                over50++;
            }
            if (stretch > 100_000_000) {
                over100++;
            }
        }

        void stop() throws InterruptedException {
            run = false;
            t.join();
        }

        double busyMs() {
            return busyNanos / 1e6;
        }

        double longestMs() {
            return longestNanos / 1e6;
        }

        private static boolean busy(StackTraceElement[] st, Thread.State state) {
            if (st.length == 0) {
                return false;
            }
            if (state == Thread.State.RUNNABLE) {
                // the idle event loop: parked in a native wait with no app/scene frames
                String top = st[0].getClassName() + "." + st[0].getMethodName();
                if (top.contains("Unsafe.park") || top.contains("Object.wait")) {
                    return false;
                }
                for (StackTraceElement e : st) {
                    String c = e.getClassName();
                    if (c.startsWith("com.editora.")
                            || c.startsWith("javafx.scene")
                            || c.startsWith("org.fxmisc")
                            || c.startsWith("org.reactfx")
                            || c.startsWith("com.sun.javafx.tk.quantum")
                            || c.startsWith("com.sun.javafx.css")
                            || c.startsWith("javafx.animation")
                            || c.startsWith("com.sun.scenario")
                            || c.startsWith("com.sun.javafx.scene")) {
                        return true;
                    }
                }
                return st.length > 12;
            }
            for (StackTraceElement e : st) {
                if (e.getClassName().startsWith("com.editora.") && !e.getClassName().contains("PerfProbe")) {
                    return true; // app code blocked on a lock / wait while holding the FX thread
                }
                if (e.getClassName().startsWith("com.sun.javafx.tk.quantum.QuantumToolkit")
                        && e.getMethodName().contains("pulse")) {
                    return true; // waiting on the render thread inside a pulse
                }
            }
            return false;
        }

        private static String[] attribute(StackTraceElement[] st) {
            String deep = null;
            String out = null;
            for (StackTraceElement e : st) {
                String c = e.getClassName();
                if (c.startsWith("com.editora.") && !c.contains("PerfProbe") && !c.contains("FxTestSupport")) {
                    String name = c.substring("com.editora.".length()).replaceAll("\\$\\$Lambda.*", "\\$λ") + "."
                            + e.getMethodName();
                    if (deep == null) {
                        deep = name;
                    }
                    out = name;
                }
            }
            String cat = category(st);
            if (deep == null) {
                return new String[] {"(toolkit) " + cat, "(toolkit) " + cat};
            }
            return new String[] {deep + "  ‹" + cat + "›", out};
        }

        private static String category(StackTraceElement[] st) {
            for (StackTraceElement e : st) {
                String c = e.getClassName();
                String m = e.getMethodName();
                if (c.startsWith("com.editora.")) {
                    return "app";
                }
                if (c.contains(".css.") || m.equals("applyCss") || m.equals("processCSS") || m.equals("doProcessCSS")) {
                    return "css";
                }
                if (c.contains("TextLayout") || c.contains("com.sun.javafx.text") || c.contains("javafx.scene.text")) {
                    return "text-layout";
                }
                if (c.startsWith("org.fxmisc.flowless")) {
                    return "flowless";
                }
                if (c.startsWith("org.fxmisc.richtext")) {
                    return "richtextfx";
                }
                if (c.startsWith("org.reactfx")) {
                    return "reactfx";
                }
                if (m.equals("layoutChildren") || m.equals("layout") || m.equals("doLayoutPass")) {
                    return "layout";
                }
                if (c.contains("quantum") || c.contains("prism") || m.contains("syncPeer") || m.contains("doSync")) {
                    return "render-sync";
                }
            }
            return st[0].getClassName().replaceAll(".*\\.", "") + "." + st[0].getMethodName();
        }

        /** Folded stacks (flame-graph input), written under probe.work as {@code <label>.folded}. */
        private static String fold(StackTraceElement[] st) {
            StringBuilder sb = new StringBuilder();
            for (int i = st.length - 1; i >= 0; i--) {
                String c = st[i].getClassName();
                if (c.contains("PerfProbe") || c.contains("FxTestSupport") || c.startsWith("java.") || c.startsWith("jdk.")
                        || c.startsWith("com.sun.glass")) {
                    continue;
                }
                String shortC = c.replaceAll("^(?:[a-z0-9_]+\\.)+", "").replaceAll("\\$\\$Lambda.*", "\\$L");
                String f = shortC + "." + st[i].getMethodName();
                if (sb.length() > 0 && sb.substring(Math.max(0, sb.length() - f.length() - 1)).equals(";" + f)) {
                    continue;
                }
                sb.append(sb.length() == 0 ? "" : ";").append(f);
            }
            return sb.toString();
        }

        void report(String label, int ops) {
            try {
                StringBuilder sb = new StringBuilder();
                folded.entrySet().stream()
                        .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                        .forEach(e -> sb.append(e.getKey()).append(' ').append(e.getValue()).append('\n'));
                Files.writeString(workRoot().resolve(label.replaceAll("[^A-Za-z0-9.]+", "_") + ".folded"), sb);
            } catch (Exception e) {
                out("dump failed %s", e);
            }
            out("%s FX stalls: longest %.1f ms; >16ms ×%d; >50ms ×%d; >100ms ×%d", label, longestMs(), over16, over50, over100);
            top(label + " by deepest app frame", deepest, ops, 22);
            top(label + " by outermost app frame", outer, ops, 12);
        }

        private void top(String title, Map<String, Integer> m, int ops, int limit) {
            out("%s (ms total | ms per op):", title);
            m.entrySet().stream()
                    .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                    .limit(limit)
                    .forEach(e -> out("    %8.1f | %7.3f  %s", e.getValue() / 1000.0, e.getValue() / 1000.0 / ops, e.getKey()));
        }
    }

    /**
     * A stand-in ACP agent for {@link #agent} and {@link #adeStart}: newline-delimited JSON-RPC on stdin/stdout, no
     * model. A prompt ending in a number N ({@code stream N}, {@code warm N}) answers with N message chunks, one every
     * 5 ms (10 when it ends in none), then ends the turn.
     *
     * <p>{@code --times DIR}: its session is {@code probe-<pid>}, and as its first turn ends it writes
     * {@code DIR/probe-<pid>.txt}, one {@code <what> <epoch µs>} line each for its JVM's start, its {@code main}, the
     * first {@code initialize}, {@code session/new} and {@code session/prompt} it read, its answers to the first two
     * ({@code <method>.answered}), and its first chunk written.
     */
    public static final class StreamAgent {
        private static final com.fasterxml.jackson.databind.ObjectMapper M =
                new com.fasterxml.jackson.databind.ObjectMapper();
        private static final String[] WORDS = {
            "The", "parser", "reads", "each", "token", "once,", "and", "`EditorBuffer`", "keeps", "the", "line", "map;",
            "a", "change", "to", "**one**", "paragraph", "re-highlights", "only", "that", "range", "of", "text."
        };

        public static void main(String[] args) throws Exception {
            long mainUs = nowUs();
            Path times = args.length >= 2 && args[0].equals("--times") ? Path.of(args[1]) : null;
            String sessionId = times == null ? "probe-session" : "probe-" + ProcessHandle.current().pid();
            Map<String, Long> heard = new java.util.LinkedHashMap<>();
            heard.put("main", mainUs);
            java.io.PrintStream out = new java.io.PrintStream(
                    new java.io.FileOutputStream(java.io.FileDescriptor.out), true, StandardCharsets.UTF_8);
            var in = new java.io.BufferedReader(new java.io.InputStreamReader(System.in, StandardCharsets.UTF_8));
            String line;
            while ((line = in.readLine()) != null) {
                long readUs = nowUs();
                if (line.isBlank()) {
                    continue;
                }
                var msg = (com.fasterxml.jackson.databind.node.ObjectNode) M.readTree(line);
                if (!msg.has("method") || !msg.has("id")) {
                    continue; // a notification, or an answer to us
                }
                var id = msg.get("id");
                var result = M.createObjectNode();
                String method = msg.get("method").asText();
                heard.putIfAbsent(method, readUs);
                switch (method) {
                    case "initialize" -> result.put("protocolVersion", 1);
                    case "session/new" -> result.put("sessionId", sessionId);
                    case "session/prompt" -> {
                        String text = msg.path("params").path("prompt").path(0).path("text").asText();
                        String[] w = text.strip().split("\\s+");
                        int n = 10;
                        try {
                            n = w.length > 1 ? Integer.parseInt(w[w.length - 1]) : 10;
                        } catch (NumberFormatException e) {
                            // a prompt with more after its number: the default
                        }
                        for (int i = 0; i < n; i++) {
                            StringBuilder chunk = new StringBuilder();
                            for (int k = 0; k < 6; k++) {
                                chunk.append(WORDS[(i * 6 + k) % WORDS.length]).append(' ');
                            }
                            if (i % 25 == 24) {
                                chunk.append("\n\n");
                            }
                            var u = M.createObjectNode().put("jsonrpc", "2.0").put("method", "session/update");
                            var p = u.putObject("params").put("sessionId", "probe-session");
                            p.putObject("update")
                                    .put("sessionUpdate", "agent_message_chunk")
                                    .putObject("content")
                                    .put("type", "text")
                                    .put("text", chunk.toString());
                            out.println(u);
                            heard.putIfAbsent("first_chunk", nowUs());
                            java.util.concurrent.locks.LockSupport.parkNanos(5_000_000);
                        }
                        result.put("stopReason", "end_turn");
                        Path file = times == null ? null : times.resolve(sessionId + ".txt");
                        if (file != null && !Files.exists(file)) {
                            StringBuilder sb = new StringBuilder("jvm ")
                                    .append(ManagementFactory.getRuntimeMXBean().getStartTime() * 1000)
                                    .append('\n');
                            heard.forEach((k, v) -> sb.append(k).append(' ').append(v).append('\n'));
                            Files.writeString(file, sb);
                        }
                    }
                    default -> {}
                }
                var reply = M.createObjectNode().put("jsonrpc", "2.0");
                reply.set("id", id);
                reply.set("result", result);
                out.println(reply);
                heard.putIfAbsent(method + ".answered", nowUs());
            }
        }

        /** Now, in µs since the epoch: comparable with the probe's clock, on the same machine. */
        private static long nowUs() {
            java.time.Instant now = java.time.Instant.now();
            return now.getEpochSecond() * 1_000_000 + now.getNano() / 1000;
        }
    }
}
