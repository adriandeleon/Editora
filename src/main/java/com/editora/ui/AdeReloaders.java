package com.editora.ui;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Which programs take a changed source file by themselves, by their command line: development servers with hot reload,
 * watchers, and servers of plain files. The Run pane does not say of one that files changed since it started
 * (docs/ade-side-panes.md, "Changed since it started"). Pure.
 */
final class AdeReloaders {

    private AdeReloaders() {}

    /** Programs that always do. */
    private static final Set<String> ALWAYS = Set.of(
            "nodemon",
            "ts-node-dev",
            "webpack-dev-server",
            "vite-node",
            "browser-sync",
            "live-server",
            "http-server",
            "http.server",
            "watchexec",
            "cargo-watch",
            "entr",
            "air",
            "quarkus:dev",
            "quarkusdev");

    /** Programs that do with one of these words after them: {@code next dev}, {@code ng serve}. */
    private static final Set<String> DEV_TOOLS = Set.of(
            "next",
            "nuxt",
            "nuxi",
            "astro",
            "remix",
            "svelte-kit",
            "gatsby",
            "ng",
            "vue-cli-service",
            "react-scripts",
            "webpack",
            "wrangler",
            "fastapi",
            "expo",
            "tsx",
            "dotnet",
            "cargo",
            "hugo",
            "mix");

    private static final Set<String> DEV_WORDS =
            Set.of("dev", "develop", "serve", "server", "start", "watch", "phx.server");

    /** Options that turn a program's own reloading on. */
    private static final Set<String> OPTIONS = Set.of("--reload", "--watch", "--watch-path", "--hot", "--continuous");

    /** Whether {@code argv} is a program that reloads its sources by itself. */
    static boolean reloads(List<String> argv) {
        boolean flask = false;
        boolean debug = false;
        for (int i = 0; i < argv.size(); i++) {
            String word = argv.get(i);
            String name = name(word);
            String next = i + 1 < argv.size() ? argv.get(i + 1) : "";
            if (ALWAYS.contains(name) || OPTIONS.contains(option(word))) {
                return true;
            }
            if (name.equals("vite") && !next.equals("preview") && !next.equals("build")) {
                return true;
            }
            if (DEV_TOOLS.contains(name) && DEV_WORDS.contains(next) && !startsBuilt(name, next)) {
                return true;
            }
            if (name.equals("manage.py") && next.equals("runserver")) {
                return !argv.contains("--noreload");
            }
            if (name.equals("rails") && (next.equals("server") || next.equals("s"))) {
                return true;
            }
            flask |= name.equals("flask");
            debug |= word.equals("--debug");
        }
        return flask && debug;
    }

    /** {@code next start}, {@code nuxt start}, {@code remix-serve}: they serve a build made before. */
    private static boolean startsBuilt(String name, String word) {
        return word.equals("start") && !name.equals("react-scripts") && !name.equals("expo");
    }

    private static String option(String word) {
        int eq = word.indexOf('=');
        return eq < 0 ? word : word.substring(0, eq);
    }

    /** The program a word names: its file name, without what makes it run ({@code .js}, {@code .cmd}). */
    private static String name(String word) {
        String w = word.replace('\\', '/');
        String file = w.substring(w.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
        for (String end : List.of(".js", ".mjs", ".cjs", ".cmd", ".exe")) {
            if (file.endsWith(end)) {
                return file.substring(0, file.length() - end.length());
            }
        }
        return file;
    }
}
