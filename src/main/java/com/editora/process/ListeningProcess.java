package com.editora.process;

import java.nio.file.Path;
import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * A process of this user that listens on one or more TCP ports, as a {@link ListeningScan} found it: a dev server, a
 * Spring Boot app, {@code python -m http.server}.
 *
 * @param pid its process id
 * @param ports the TCP ports it listens on, ascending, no repeats
 * @param argv its command line, the program first; empty when it could not be read
 * @param cwd its working directory; null where the OS does not tell it cheaply (Windows)
 */
public record ListeningProcess(
        long pid,
        List<Integer> ports,
        List<String> argv,
        @Nullable Path cwd) {

    public ListeningProcess {
        ports = List.copyOf(ports);
        argv = List.copyOf(argv);
    }
}
