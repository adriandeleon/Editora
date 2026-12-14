package com.editora.vfs;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.apache.sshd.server.SshServer;
import org.apache.sshd.server.keyprovider.SimpleGeneratorHostKeyProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

/**
 * Stopping an embedded SSH server cannot race its own channel group: see {@link EmbeddedSshServers} for the
 * Windows-only "Executor has been shut down" that a stock {@code SshServer.stop(true)} let through.
 */
class EmbeddedSshServersTest {

    @TempDir
    Path dir;

    private SshServer started(SshServer server) throws Exception {
        server.setHost("127.0.0.1");
        server.setPort(0);
        server.setKeyPairProvider(new SimpleGeneratorHostKeyProvider(dir.resolve("host-key.ser")));
        server.start();
        return server;
    }

    @Test
    void theGroupIsShutOnlyOnceTheAbortedAcceptIsHandedOver() throws Exception {
        SshServer server = started(EmbeddedSshServers.create());
        EmbeddedSshServers.SettlingServiceFactory factory =
                assertInstanceOf(EmbeddedSshServers.SettlingServiceFactory.class, server.getIoServiceFactory());
        assertEquals(1, factory.acceptors().size());
        EmbeddedSshServers.SettlingAcceptor acceptor = factory.acceptors().getFirst();
        assertEquals(1, acceptor.pending(), "a listening server keeps one accept pending");

        server.stop(true);

        assertEquals(0, factory.pendingAtShutdown(), "the channel group was shut with an accept not handed over");
        assertEquals(0, acceptor.pending());
    }

    /**
     * Starts and stops servers in a loop and counts "Executor has been shut down" on any thread. On Linux it passes
     * either way. On Windows, {@code -Dssh.stopRace.stock=true -Dssh.stopRace.rounds=500} runs stock servers and shows
     * the race; the default runs {@link EmbeddedSshServers#create()} servers, which must never show it.
     */
    @Test
    void startingAndStoppingServersNeverRejectsAnAcceptHandOver() throws Exception {
        int rounds = Integer.getInteger("ssh.stopRace.rounds", 20);
        boolean stock = Boolean.getBoolean("ssh.stopRace.stock");
        List<String> rejected = new CopyOnWriteArrayList<>();
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, failure) -> {
            if (failure instanceof IllegalStateException
                    && "Executor has been shut down".equals(failure.getMessage())) {
                rejected.add(thread.getName());
            } else if (previous != null) {
                previous.uncaughtException(thread, failure);
            }
        });
        try {
            for (int i = 0; i < rounds; i++) {
                SshServer server = started(stock ? SshServer.setUpDefaultServer() : EmbeddedSshServers.create());
                server.stop(true);
            }
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previous);
        }
        assertEquals(
                List.of(),
                rejected,
                rejected.size() + " of " + rounds + " " + (stock ? "stock" : "EmbeddedSshServers")
                        + " server stops had an aborted accept rejected by the shut channel group");
    }
}
