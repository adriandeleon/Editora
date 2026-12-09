package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import com.editora.github.ChecksParser;
import com.editora.github.Forge;
import com.editora.github.PrCreateArgs;
import com.editora.github.PrThreads;
import com.editora.github.PrViewParser;
import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;

/**
 * A fake forge and git for the ADE's PR pane, banner and Open PR: it answers what a test set, at once, and records
 * every call. Nothing reaches a remote. FX thread.
 */
final class FakePrHost implements AdePrHost {

    volatile AdePr.Branch branch =
            new AdePr.Branch(null, "agent/fix", "main", 2, 1, "origin/agent/fix", 0, "origin", "");
    volatile AdePr.Where where = AdePr.Where.on(Forge.GITHUB);
    volatile AdePr.Status status = AdePr.Status.NONE;
    volatile ProcessRunner.Result push = new ProcessRunner.Result(0, "", "");
    volatile ProcessRunner.Result create = new ProcessRunner.Result(0, "https://github.com/o/r/pull/42\n", "");
    volatile String log = "error: expected 1 but was 2\nBUILD FAILURE";

    /** Every call, in order: {@code branch}, {@code where}, {@code status 12 threads}, {@code push agent/fix}, … */
    final List<String> calls = new CopyOnWriteArrayList<>();

    final List<PrCreateArgs.Request> created = new CopyOnWriteArrayList<>();
    final List<String> opened = new CopyOnWriteArrayList<>();

    @Override
    public void branch(Path folder, String b, String base, Consumer<AdePr.Branch> done) {
        calls.add("branch");
        done.accept(branch);
    }

    @Override
    public void where(Path folder, Consumer<AdePr.Where> done) {
        calls.add("where");
        done.accept(where);
    }

    @Override
    public void status(Path folder, Forge forge, int number, boolean threads, Consumer<AdePr.Status> done) {
        calls.add("status " + number + (threads ? " threads" : ""));
        done.accept(status);
    }

    @Override
    public void push(Path folder, String b, Consumer<ProcessRunner.Result> done) {
        calls.add("push " + b);
        done.accept(push);
    }

    @Override
    public void create(Path folder, Forge forge, PrCreateArgs.Request request, Consumer<ProcessRunner.Result> done) {
        calls.add("create " + request.base());
        created.add(request);
        done.accept(create);
    }

    /** Holds the failing log until the test runs {@link #heldLog}. */
    boolean holdLog;

    /** The held log's delivery; null when none is held. */
    @Nullable
    Runnable heldLog;

    @Override
    public void failedLog(Path folder, Forge forge, List<ChecksParser.CheckRun> failing, Consumer<String> done) {
        calls.add("log " + failing.size());
        if (holdLog) {
            heldLog = () -> done.accept(log); // the test lets it arrive, as a slow forge would
            return;
        }
        done.accept(log);
    }

    @Override
    public void openPrInIde(Path folder, Forge forge, int number) {
        opened.add("pr " + forge.id() + " " + number);
    }

    @Override
    public void openInIde(Path folder, Path file, int line) {
        opened.add(file + ":" + line);
    }

    long statusCalls() {
        return calls.stream().filter(c -> c.startsWith("status")).count();
    }

    /** An open pull request {@code number} with {@code runs} and one review thread on {@code src/A.java} line 7. */
    static AdePr.Status open(int number, ChecksParser.CheckRun... runs) {
        return withState(number, "OPEN", runs);
    }

    static AdePr.Status withState(int number, String state, ChecksParser.CheckRun... runs) {
        PrViewParser.PrDetail pr = new PrViewParser.PrDetail(
                number,
                "Fix the parser",
                "",
                "me",
                "main",
                "agent/fix",
                state,
                "https://github.com/o/r/pull/" + number,
                3,
                1,
                "abc");
        PrThreads.Thread thread = new PrThreads.Thread(
                "T1",
                "src/A.java",
                false,
                7,
                7,
                false,
                false,
                List.of(new PrThreads.Comment("rev", "Rename this\nplease", "", "")),
                7);
        return new AdePr.Status(pr, List.of(runs), List.of(thread), "");
    }

    static ChecksParser.CheckRun check(String name, String bucket) {
        return new ChecksParser.CheckRun(name, "CI", bucket, "https://github.com/o/r/actions/runs/99/job/1");
    }
}
