package com.editora.vfs;

import java.io.OutputStream;
import java.nio.file.Path;
import java.time.Duration;

import org.apache.sshd.client.channel.ChannelExec;
import org.apache.sshd.client.session.ClientSession;
import org.apache.sshd.sftp.client.fs.SftpFileSystem;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Closing a window ends its connections the way {@code ssh} does — each channel closed with the host — before the
 * shared client stops. It used to drop them and stop the client at once: a host still sending (a debug adapter's
 * last answer, a command's output) had its data read by the JDK just as the client's threads shut down, and the
 * hand-over threw "Executor has been shut down" on a JDK thread (RemoteDebugFxTest, CI 2026-12-13).
 */
@Tag("fx")
@DisabledOnOs(OS.WINDOWS) // the server runs the command with /bin/sh
class RemoteFileSystemsShutdownFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage(); // the engine reports its connect on the FX thread
    }

    @TempDir
    Path base;

    private EmbeddedSftpFixture sftp;

    @BeforeEach
    void setUp() throws Exception {
        sftp = EmbeddedSftpFixture.startWithShell(base);
    }

    @AfterEach
    void tearDown() throws Exception {
        sftp.close();
    }

    /** A command whose output keeps coming, as a host's is when the window closes under it. */
    private ChannelExec streaming() throws Exception {
        ClientSession session = ((SftpFileSystem) sftp.remotePath("").getFileSystem()).getClientSession();
        ChannelExec channel = session.createExecChannel("yes");
        channel.setOut(OutputStream.nullOutputStream());
        channel.setErr(OutputStream.nullOutputStream());
        channel.open().verify(Duration.ofSeconds(10));
        return channel;
    }

    @Test
    void aShutdownClosesEachChannelWithTheHostBeforeLettingGoOfTheClient() throws Exception {
        ChannelExec command = streaming();

        sftp.fileSystems().shutdown();

        assertTrue(sftp.awaitConnectionsEnded(), "the connection ended");
        assertTrue(sftp.channelsOpened() >= 1, "the command's channel, at least");
        assertEquals(
                sftp.channelsOpened(),
                sftp.channelsClosedByClient(),
                "the host was told each channel closed before the connection ended");
        assertTrue(command.isClosed());
    }

    @Test
    void aHostThatNeverAnswersTheCloseIsDroppedAfterAWhile() throws Exception {
        ChannelExec command = streaming();
        sftp.ignoreChannelCloses();
        long start = System.nanoTime();

        sftp.fileSystems().shutdown();

        assertTrue(sftp.awaitConnectionsEnded(), "dropped in the end");
        assertTrue(
                System.nanoTime() - start >= Duration.ofSeconds(1).toNanos(),
                "it waited for the host's answer before dropping the connection");
        assertTrue(command.isClosed());
        assertFalse(sftp.fileSystems().isConnected(sftp.connection().id()));
    }
}
