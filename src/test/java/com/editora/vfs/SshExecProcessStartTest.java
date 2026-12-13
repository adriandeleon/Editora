package com.editora.vfs;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.time.Duration;

import org.apache.sshd.client.session.ClientSession;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Starting a command on a connection that is closing fails with an IOException, as any other start failure. */
class SshExecProcessStartTest {

    /**
     * CI, 2026-12-11 (RemoteWatcherFxTest): a window closed while its repository scan started a command, and MINA's
     * IllegalStateException ("not registered because session is being closed") ended the scan's thread as an
     * uncaught exception, past ProcessRunner, whose callers expect exit -1 for a command that could not start.
     */
    @Test
    void aSessionThatIsClosingFailsTheStartWithAnIOException() {
        ClientSession closing = (ClientSession) Proxy.newProxyInstance(
                ClientSession.class.getClassLoader(), new Class<?>[] {ClientSession.class}, (proxy, method, args) -> {
                    if (method.getName().equals("createExecChannel")) {
                        throw new IllegalStateException("Channel id=2 not registered because session is being closed");
                    }
                    if (method.getName().equals("toString")) {
                        return "closing session";
                    }
                    if (method.getReturnType() == boolean.class) {
                        return false; // isOpen() and the like
                    }
                    return null;
                });
        IOException e = assertThrows(
                IOException.class, () -> SshExecProcess.start(closing, "test", "true", Duration.ofSeconds(5)));
        assertInstanceOf(IllegalStateException.class, e.getCause());
    }
}
