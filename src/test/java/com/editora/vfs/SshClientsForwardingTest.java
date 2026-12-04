package com.editora.vfs;

import org.apache.sshd.common.util.net.SshdSocketAddress;
import org.apache.sshd.server.forward.TcpForwardingFilter;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a server may open on this machine through the SSH client: only a forward back it was asked for, to loopback. */
class SshClientsForwardingTest {

    @Test
    void onlyAConnectionToAForwardBackOnLoopbackIsLetThrough() {
        assertTrue(
                SshClients.forwardedBack(TcpForwardingFilter.Type.Forwarded, new SshdSocketAddress("127.0.0.1", 4000)));
        assertTrue(
                SshClients.forwardedBack(TcpForwardingFilter.Type.Forwarded, new SshdSocketAddress("localhost", 4000)));
        assertFalse(
                SshClients.forwardedBack(TcpForwardingFilter.Type.Direct, new SshdSocketAddress("127.0.0.1", 4000)),
                "a connection the server asks to open on its own");
        assertFalse(
                SshClients.forwardedBack(
                        TcpForwardingFilter.Type.Forwarded, new SshdSocketAddress("192.168.1.5", 4000)),
                "anywhere but this machine");
    }
}
