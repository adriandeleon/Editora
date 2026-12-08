package com.editora.project;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.process.CommandLog;

/**
 * One {@link CommandLog} that forwards to every subscriber: a shared {@code GitService} has one log slot, and each
 * holder that shows the commands (a window's Output "Git" tab) subscribes here. A subscriber that throws is logged
 * and skipped, so one broken console never hides a command from the others. Thread-safe; called on the service's
 * worker threads, like any {@code CommandLog}.
 */
public final class CommandLogMulticast implements CommandLog {

    private static final Logger LOG = Logger.getLogger(CommandLogMulticast.class.getName());

    private final List<CommandLog> subscribers = new CopyOnWriteArrayList<>();

    /** Adds {@code log}; running the returned handle removes it (twice is harmless). */
    public Runnable subscribe(CommandLog log) {
        subscribers.add(log);
        return () -> subscribers.remove(log);
    }

    /** How many logs are subscribed (tests). */
    int size() {
        return subscribers.size();
    }

    @Override
    public void record(Entry entry) {
        for (CommandLog log : subscribers) {
            try {
                log.record(entry);
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "A command log refused an entry", e);
            }
        }
    }

    @Override
    public void started(List<String> argv) {
        for (CommandLog log : subscribers) {
            try {
                log.started(argv);
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "A command log refused a start", e);
            }
        }
    }

    @Override
    public void progress(String line, boolean transientLine) {
        for (CommandLog log : subscribers) {
            try {
                log.progress(line, transientLine);
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "A command log refused a progress line", e);
            }
        }
    }
}
