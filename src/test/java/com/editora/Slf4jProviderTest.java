package com.editora;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.helpers.NOPLoggerFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * SLF4J, through which MINA SSHD, JediTerm and pty4j log, reaches java.util.logging and so Editora's debug log.
 * Without a provider it was a no-op: an SFTP handshake failure left no trace (the r/java review, 2026-11-28).
 */
class Slf4jProviderTest {

    @Test
    void slf4jMessagesReachJavaUtilLogging() {
        assertFalse(LoggerFactory.getILoggerFactory() instanceof NOPLoggerFactory, "a provider is bound");
        Logger jul = Logger.getLogger("org.apache.sshd.test.Slf4jProviderTest");
        List<String> heard = new CopyOnWriteArrayList<>();
        Handler handler = new Handler() {
            @Override
            public void publish(LogRecord r) {
                heard.add(r.getLevel() + " " + r.getMessage());
            }

            @Override
            public void flush() {}

            @Override
            public void close() {}
        };
        jul.addHandler(handler);
        try {
            LoggerFactory.getLogger("org.apache.sshd.test.Slf4jProviderTest").warn("handshake failed");
            assertEquals(List.of(Level.WARNING + " handshake failed"), heard);
        } finally {
            jul.removeHandler(handler);
        }
    }
}
