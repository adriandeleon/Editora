package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.editora.config.Settings;
import com.editora.run.NodeRunPlan;
import com.editora.test.NodeSpecParser;
import com.editora.test.NodeTestNames;
import com.editora.test.ParsedSuite;
import com.editora.test.TapParser;
import com.editora.test.TestNode;
import com.editora.test.TestNodeKind;
import com.editora.test.TestResultParser;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Runs a Node.js test file's tests — the ▶ of a {@code *.test.js}, {@code *.spec.ts} or {@code test/…} file —
 * as {@code node --test <file>} with TAP on stdout (read into Test Results) and node's spec report on stderr (shown
 * in the Run console)
 * (the spec reporter is read too, should a shebang or option change the reporter). Rerun, Rerun Failed and
 * Rerun This Test come back here and filter by the test's exact name ({@link NodeTestNames}).
 */
final class NodeTestRunner {

    /** What the runner needs from its window. */
    interface Host {
        RunCoordinator runCoordinator();

        TestRunCoordinator testRunCoordinator();

        @Nullable
        Path projectRoot();

        Settings settings();

        void setStatus(String message);

        /** Opens a failure's stack frame, running {@code fallback} when it does not resolve. */
        void openFrame(TestNode node, Runnable fallback);
    }

    private final Host host;

    NodeTestRunner(Host host) {
        this.host = host;
    }

    /** Runs every test in {@code file}. */
    void run(Path file) {
        start(file, List.of());
    }

    /**
     * Runs the tests of {@code file} that Node's {@code nodeFlags} pick ({@code --test-name-pattern …}): Run Test at
     * Caret, into Test Results as Run File's run goes; Rerun runs the same.
     */
    void run(Path file, List<String> nodeFlags) {
        startWith(file, nodeFlags, () -> run(file, nodeFlags));
    }

    /** Runs the tests of {@code file} named {@code rowNames} (Test Results rows; empty = all). */
    private void start(Path file, List<String> rowNames) {
        startWith(file, NodeTestNames.nodeFlags(rowNames), () -> start(file, rowNames));
    }

    /** Runs {@code file}'s tests with {@code nodeFlags}; {@code again} is what Rerun does. */
    private void startWith(Path file, List<String> nodeFlags, Runnable again) {
        String label = file.getFileName().toString();
        NodeRunLauncher.plan(
                new NodeRunLauncher.Spec(
                        file,
                        host.projectRoot(),
                        "",
                        host.settings().getNodePath(),
                        List.of(),
                        nodeFlags,
                        true,
                        Map.of(),
                        null),
                ready -> launch(file, label, again, ready));
    }

    private void launch(Path file, String label, Runnable again, NodeRunLauncher.Ready ready) {
        if (ready.plan().error() != null) {
            host.setStatus(tr(ready.plan().error()));
            return;
        }
        boolean[] shown = {false};
        boolean[] launchFailed = {false};
        TestResultParser[] parser = {null};
        List<String> sniff = new ArrayList<>();
        // TAP on stdout for the tree, node's spec report on stderr for the console.
        boolean split = NodeRunPlan.splitReporters(ready.plan().argv());
        TestParseQueue parses = new TestParseQueue("node-test-output-parse", this::results);
        RunCoordinator.TestStream hooks = new RunCoordinator.TestStream() {
            @Override
            public @Nullable Boolean console(String text, boolean stderr) {
                return !split ? Boolean.valueOf(stderr) : stderr ? Boolean.FALSE : null;
            }

            @Override
            public void line(String text, boolean stderr) {
                if (!shown[0] || (split && stderr)) {
                    return;
                }
                parses.parse(() -> parse(text, stderr)); // on the parse thread, in order (PERF-01, Pauta 6.2.0)
            }

            /** On the parse thread: sniffs the reporter, then parses with it. */
            private List<ParsedSuite> parse(String text, boolean stderr) {
                if (parser[0] == null) {
                    sniff.add(text);
                    if (TapParser.looksLikeTap(sniff)) {
                        parser[0] = new TapParser(label);
                    } else if (NodeSpecParser.looksLikeSpec(sniff)) {
                        parser[0] = new NodeSpecParser(label);
                    } else {
                        if (sniff.size() > 200) {
                            sniff.clear();
                        }
                        return List.of();
                    }
                    List<ParsedSuite> found = new ArrayList<>();
                    for (String s : sniff) {
                        found.addAll(parser[0].onLine(s, false));
                    }
                    sniff.clear();
                    return found;
                }
                return parser[0].onLine(text, stderr);
            }

            @Override
            public void exit(int code) {
                if (!shown[0]) {
                    launchFailed[0] = true;
                    return;
                }
                parses.parse(() -> parser[0] != null ? parser[0].onExit(code) : List.of());
                parses.then(() -> host.testRunCoordinator().finishExternalRun(code));
            }
        };
        host.runCoordinator()
                .runTests(
                        label,
                        ready.dir(),
                        ready.plan().argv(),
                        ready.plan().env(),
                        file,
                        hooks,
                        again,
                        () -> shown[0] = !launchFailed[0]
                                && host.testRunCoordinator().startExternalRun(label, ready.dir(), driver(file)));
    }

    private void results(List<ParsedSuite> suites) {
        if (!suites.isEmpty()) {
            host.testRunCoordinator().externalResults(suites);
        }
    }

    private TestRunCoordinator.ExternalRun driver(Path file) {
        return new TestRunCoordinator.ExternalRun() {
            @Override
            public void rerun() {
                start(file, List.of());
            }

            @Override
            public void rerunFailed(List<TestNode> failed) {
                start(file, names(failed));
            }

            @Override
            public void runOne(TestNode node) {
                start(file, node.kind() == TestNodeKind.TEST ? names(List.of(node)) : List.of());
            }

            @Override
            public void stop() {
                host.runCoordinator().stopRun();
            }

            @Override
            public void jump(TestNode node) {
                host.openFrame(node, () -> host.setStatus(tr("status.run.linkNotFound", node.displayName())));
            }
        };
    }

    private static List<String> names(List<TestNode> nodes) {
        List<String> names = nodes.stream()
                .map(TestNode::methodName)
                .filter(Objects::nonNull)
                .toList();
        // A row for a whole file (it failed to load) has no test name to filter by: rerun the file.
        return names.stream().anyMatch(TapParser::isFileResult) ? List.of() : names;
    }
}
