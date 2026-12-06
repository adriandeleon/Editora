package com.editora.ui;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;

import com.editora.build.OutputStyle;
import com.editora.editor.UiZoom;
import com.editora.git.GitOutputDiffs;
import com.editora.process.CommandLog;
import com.editora.process.CommandLogFormat;
import com.editora.run.StackTraceLinks;
import org.jspecify.annotations.Nullable;

/**
 * The shared <b>Output</b> tool window: a {@link TabPane} with one {@link BuildToolPanel} tab per build
 * tool that has run (Maven/npm/Cargo/Go/Gradle), so a polyglot repo gets a tab per active build instead of five
 * separate tool windows. Every {@code BuildCoordinator} streams here through an <em>owner</em>-routed API (the
 * owner is the coordinator): {@link #started} lazily creates the tool's tab (titled with the tool name) and
 * selects it, and {@link #appendOutput}/{@link #finished}/{@link #failed} route to that tool's own console, so
 * two concurrent builds stream side by side into their own tabs without interleaving. Tabs persist for the
 * session (bounded — at most one per tool), so a finished build's output stays readable. A tab whose build is
 * running carries a spinner in its title, so a build in a tab the user is not looking at still reads as live.
 *
 * <p>It is not only builds: any CLI Editora runs on the user's behalf can claim a tab through the same
 * owner-routed API. {@link #started}/{@link #appendOutput}/{@link #finished} are the <em>streaming</em> shape
 * (a build, a CI log), while {@link #logCommand} is the <em>transcript</em> shape for short one-shot commands
 * — today the Git and GitHub tabs, which accumulate {@code git}/{@code gh} invocations rather than replacing
 * the tab's contents per run.
 */
public final class BuildOutputPanel extends TabPane implements ToolWindowContent {

    private final Map<Object, BuildToolPanel> consoles = new IdentityHashMap<>();
    private final Map<Object, Tab> tabs = new IdentityHashMap<>();

    /** Applied to every console (kept so lazily-created tabs match): the editor code-area font. */
    private @Nullable String fontFamily;

    private int fontSize;
    /** The clicked-stack-trace-link handler shared by every console. */
    private @Nullable Consumer<StackTraceLinks.Link> onLink;

    private @Nullable Consumer<String> onUrl;

    private @Nullable Consumer<GitOutputDiffs.Target> onGitDiff;

    public BuildOutputPanel() {
        getStyleClass().add("build-output-tabs");
        setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE); // one bounded tab per tool; persist for the session
    }

    /** The clicked-file-path handler for every tab's console output (jump to it). */
    public void setOnLink(Consumer<StackTraceLinks.Link> onLink) {
        this.onLink = onLink;
        consoles.values().forEach(c -> c.setOnLink(onLink));
    }

    /** The browser opener shared by URLs in every output tab. */
    public void setOnUrl(Consumer<String> onUrl) {
        this.onUrl = onUrl;
        consoles.values().forEach(c -> c.setOnUrl(onUrl));
    }

    /** Opens a pulled file's diff from its change graph in the Git transcript. */
    public void setOnGitDiff(Consumer<GitOutputDiffs.Target> onGitDiff) {
        this.onGitDiff = onGitDiff;
        consoles.values().forEach(c -> c.setOnGitDiff(onGitDiff));
    }

    /** Matches every console's font to the editor's code-area font (family + effective size). */
    public void setOutputFont(String family, int size) {
        this.fontFamily = family;
        this.fontSize = size;
        consoles.values().forEach(c -> c.setOutputFont(family, size));
    }

    /** A build starts: get-or-create {@code owner}'s tab (titled {@code toolName}), select it, and begin. */
    public void started(Object owner, String toolName, String header, OutputStyle style, Runnable onStop) {
        BuildToolPanel console = consoleFor(owner, toolName);
        getSelectionModel().select(tabs.get(owner));
        console.started(header, style, onStop);
    }

    /**
     * Appends one finished command to {@code owner}'s transcript tab, creating it (titled {@code tabTitle})
     * on first use. Deliberately does <em>not</em> select the tab or open the tool window: a commit or a
     * {@code gh pr list} is a side effect of what the user is already doing, and yanking the console open —
     * or off the build they are watching — would be the tail wagging the dog. They open Output when
     * they want to read it; the transcript is waiting.
     */
    public void logCommand(Object owner, String tabTitle, CommandLog.Entry entry) {
        boolean git = isGitCommand(entry.argv());
        BuildToolPanel console = transcriptFor(owner, tabTitle, git);
        if (entry.streamed()) {
            console.setLogStop(null); // the command commandStarted announced has ended
        }
        OutputStyle outputStyle = git ? OutputStyle.git() : OutputStyle.passthrough();
        for (CommandLogFormat.Line line : CommandLogFormat.format(entry)) {
            String style = line.styleClass() == null ? outputStyle.styleClassFor(line.text()) : line.styleClass();
            console.appendStyled(line.text(), style);
        }
        console.setLogStatus(CommandLogFormat.commandLine(entry.argv()));
    }

    /** Selects an existing transcript tab without creating one or changing its contents. */
    public void selectTab(Object owner) {
        Tab tab = tabs.get(owner);
        if (tab != null) {
            getSelectionModel().select(tab);
        }
    }

    /**
     * A long command (a clone) starts: echo it into {@code owner}'s transcript now, so the tab shows what is
     * running while it runs. Its output follows through {@link #commandProgress} and its exit through
     * {@link #logCommand} with a {@code streamed} entry. Until then the tab's Stop button runs {@code onStop}.
     */
    public void commandStarted(Object owner, String tabTitle, List<String> argv, Runnable onStop) {
        BuildToolPanel console = transcriptFor(owner, tabTitle, isGitCommand(argv));
        console.setLogStop(onStop);
        String echo = CommandLogFormat.commandLine(argv);
        console.appendStyled(echo, CommandLogFormat.ECHO_STYLE);
        console.setLogStatus(echo);
    }

    /** One line of the command last {@link #commandStarted} in {@code owner}'s transcript. */
    public void commandProgress(Object owner, String line, boolean transientLine) {
        BuildToolPanel console = consoles.get(owner);
        if (console != null) {
            // Off a terminal, git pads the remote's progress lines with spaces to erase the previous one.
            String text = line.stripTrailing();
            console.appendProgress(text, OutputStyle.git().styleClassFor(text), transientLine);
        }
    }

    private BuildToolPanel transcriptFor(Object owner, String tabTitle, boolean git) {
        BuildToolPanel console = consoleFor(owner, tabTitle);
        console.setLogMode(true);
        console.setGitTranscript(git);
        return console;
    }

    private static boolean isGitCommand(List<String> argv) {
        return argv != null && !argv.isEmpty() && "git".equals(argv.get(0));
    }

    /** Whether any tab exists yet — the tool window is worth offering only once something has run. */
    public boolean hasTabs() {
        return !getTabs().isEmpty();
    }

    public void appendOutput(Object owner, String line, boolean stderr) {
        BuildToolPanel console = consoles.get(owner);
        if (console != null) {
            console.appendOutput(line, stderr);
        }
    }

    /** Shows the runtime {@code owner}'s current build runs under (an npm script's Node). */
    public void setRuntime(Object owner, com.editora.run.@Nullable RuntimeVersion version) {
        BuildToolPanel console = consoles.get(owner);
        if (console != null) {
            console.setRuntime(version);
        }
    }

    public void finished(Object owner, int code) {
        BuildToolPanel console = consoles.get(owner);
        if (console != null) {
            console.finished(code);
        }
    }

    /** {@code owner}'s build ended because the user stopped it: the header reads "Stopped", not an exit code. */
    public void stopped(Object owner) {
        BuildToolPanel console = consoles.get(owner);
        if (console != null) {
            console.stopped();
        }
    }

    public void failed(Object owner, String message) {
        BuildToolPanel console = consoles.get(owner);
        if (console != null) {
            console.failed(message);
        }
    }

    private BuildToolPanel consoleFor(Object owner, String toolName) {
        BuildToolPanel console = consoles.get(owner);
        if (console == null) {
            console = new BuildToolPanel();
            console.setTitle(toolName);
            if (onLink != null) {
                console.setOnLink(onLink);
            }
            if (onUrl != null) {
                console.setOnUrl(onUrl);
            }
            if (onGitDiff != null) {
                console.setOnGitDiff(onGitDiff);
            }
            if (fontFamily != null) {
                console.setOutputFont(fontFamily, fontSize);
            }
            Tab tab = new Tab(toolName, console);
            ProgressIndicator titleSpinner = RunPanel.busySpinner();
            UiZoom.prefSize(titleSpinner, 11, 11);
            UiZoom.maxSize(titleSpinner, 11, 11);
            RunPanel.showSpinner(titleSpinner, true);
            // Attached only while running, so an idle tab's title keeps no gap where the spinner was.
            console.runningProperty().addListener((obs, was, now) -> tab.setGraphic(now ? titleSpinner : null));
            consoles.put(owner, console);
            tabs.put(owner, tab);
            getTabs().add(tab);
        }
        return console;
    }

    @Override
    public void focusFirstItem() {
        Tab selected = getSelectionModel().getSelectedItem();
        if (selected != null && selected.getContent() instanceof ToolWindowContent content) {
            content.focusFirstItem();
        }
    }

    /** The console of the tab that is showing, or null before anything has run. */
    private @Nullable BuildToolPanel shownConsole() {
        Tab selected = getSelectionModel().getSelectedItem();
        return selected != null && selected.getContent() instanceof BuildToolPanel console ? console : null;
    }

    /** Opens the shown console's find bar, or steps to its next match when it is open; false when there is no console. */
    boolean findInShownOutput() {
        BuildToolPanel console = shownConsole();
        if (console == null) {
            return false;
        }
        console.openFind();
        return true;
    }

    /** Shows or hides the filter bar over the shown console; false when there is no console. */
    boolean filterShownOutput() {
        BuildToolPanel console = shownConsole();
        if (console == null) {
            return false;
        }
        console.toggleFilter();
        return true;
    }

    /** Saves the shown console's output to a file the user picks; false when there is no console. */
    boolean saveShownOutput() {
        BuildToolPanel console = shownConsole();
        if (console == null) {
            return false;
        }
        console.saveOutput();
        return true;
    }

    /** Shows the shown console's previous run, or goes back to the current one; false when it has none. */
    boolean toggleShownPreviousRun() {
        BuildToolPanel console = shownConsole();
        return console != null && console.togglePreviousRun();
    }
}
