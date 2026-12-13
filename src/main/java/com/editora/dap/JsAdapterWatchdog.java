package com.editora.dap;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.jspecify.annotations.Nullable;

/**
 * Ends a local js-debug server when the Editora that started it is gone, however it went. js-debug's {@code
 * dapDebugServer.js} talks DAP over TCP and never reads its stdin; Editora keeps the write end of that pipe until it
 * stops the server. The script here, loaded with {@code node --require} ahead of the server, exits on end of input: the
 * operating system closes the pipe when Editora's process ends, a {@code kill -9} and a test JVM that never stopped its
 * sessions included. {@link com.editora.process.ProcessRegistry}'s shutdown hook and startup reaping cover only an app
 * with its own configuration folder; 30 servers from killed test and screenshot runs were found still listening, ten
 * days on, on 2026-12-11. The same idea as {@code ChromiumProcess}'s watchdog, without a second process.
 */
final class JsAdapterWatchdog {

    private static final Logger LOG = Logger.getLogger(JsAdapterWatchdog.class.getName());

    /**
     * The script: exit once stdin ends or fails. Reading it keeps no server alive that would otherwise stop. Node loads
     * a {@code --require} script in every worker thread too, where stdin ends at once and {@code process.exit} ends the
     * thread: js-debug hashes scripts in one, and without it no stop ever showed its frames. So it acts only in the
     * server's main thread, and not in a node child js-debug starts with its own arguments.
     */
    static final String SCRIPT = """
            'use strict';
            // Editora: end this js-debug server when Editora, which holds the other end of stdin, is gone.
            if (require('worker_threads').isMainThread
                && require('path').basename(process.argv[1] || '') === 'dapDebugServer.js') {
              process.stdin.on('end', () => process.exit(0));
              process.stdin.on('error', () => process.exit(0));
              process.stdin.resume();
            }
            """;

    private static final Object LOCK = new Object();
    private static @Nullable Path written;
    private static boolean failed;

    private JsAdapterWatchdog() {}

    /**
     * The command that runs js-debug's {@code server} on {@code node}, on a port it picks, with the watchdog loaded
     * first; without it when its file cannot be written (the server then lives as before).
     */
    static List<String> command(String node, Path server) {
        List<String> cmd = new ArrayList<>();
        cmd.add(node);
        Path script = script();
        if (script != null) {
            cmd.add("--require");
            cmd.add(script.toString());
        }
        cmd.add(server.toString());
        cmd.add("0");
        cmd.add("127.0.0.1");
        return cmd;
    }

    /** The script's file, written once per run into a new temporary file only this user can write; null on failure. */
    static @Nullable Path script() {
        synchronized (LOCK) {
            Path p = written;
            if (p != null && Files.isRegularFile(p)) {
                return p;
            }
            if (failed) {
                return null;
            }
            try {
                p = Files.createTempFile("editora-js-debug-watchdog-", ".cjs");
                Files.writeString(p, SCRIPT);
                p.toFile().deleteOnExit(); // node reads it at its start; a server still running needs it no more
                written = p;
                return p;
            } catch (IOException | RuntimeException e) {
                failed = true;
                LOG.log(Level.FINE, "js-debug watchdog not written", e);
                return null;
            }
        }
    }
}
