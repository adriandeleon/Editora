package com.editora.github;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;

/**
 * A {@link ForgeCli.Calls} that never starts a process: each call is answered by the first rule whose text its joined
 * arguments contain (so put the more specific rule first), and every call is recorded. Unscripted calls fail.
 */
final class ScriptedCalls implements ForgeCli.Calls {

    final Map<String, ProcessRunner.Result> rules = new LinkedHashMap<>();
    final List<String> calls = new ArrayList<>();
    final List<String> silent = new ArrayList<>();

    ScriptedCalls on(String needle, ProcessRunner.Result r) {
        rules.put(needle, r);
        return this;
    }

    ScriptedCalls ok(String needle, String out) {
        return on(needle, new ProcessRunner.Result(0, out, ""));
    }

    ScriptedCalls fail(String needle, String err) {
        return on(needle, new ProcessRunner.Result(1, "", err));
    }

    /** A recorded answer under {@code prwatch/}. */
    static String fixture(String name) {
        try (InputStream in = ScriptedCalls.class.getResourceAsStream("prwatch/" + name)) {
            if (in == null) {
                throw new IllegalArgumentException("no fixture " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    int count(String needle) {
        return (int) calls.stream().filter(c -> c.contains(needle)).count();
    }

    @Override
    public @Nullable Path dir() {
        return null;
    }

    @Override
    public ProcessRunner.Result logged(Duration timeout, String... args) {
        return answer(String.join(" ", args));
    }

    @Override
    public ProcessRunner.Result silent(Duration timeout, String... args) {
        String joined = String.join(" ", args);
        silent.add(joined);
        return answer(joined);
    }

    @Override
    public ProcessRunner.Result tail(Duration timeout, TailLines tail, String... args) {
        ProcessRunner.Result r = answer(String.join(" ", args));
        r.out().lines().forEach(tail::add);
        return r;
    }

    @Override
    public ProcessRunner.Result invoke(Duration timeout, GhInvocation invocation) {
        return answer(String.join(" ", invocation.args()));
    }

    @Override
    public boolean cancelled() {
        return false;
    }

    private ProcessRunner.Result answer(String args) {
        calls.add(args);
        for (Map.Entry<String, ProcessRunner.Result> e : rules.entrySet()) {
            if (args.contains(e.getKey())) {
                return e.getValue();
            }
        }
        return new ProcessRunner.Result(1, "", "unscripted: " + args);
    }
}
