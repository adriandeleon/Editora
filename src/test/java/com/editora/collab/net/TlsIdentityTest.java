package com.editora.collab.net;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The host's certificate, built by hand in DER: the JDK parses it and its signature checks; a guest pinned to it
 * completes TLS 1.3; a guest pinned to another certificate does not.
 */
class TlsIdentityTest {

    @Test
    void theCertificateIsWellFormedAndSelfSigned() throws Exception {
        TlsIdentity id = TlsIdentity.generate();
        id.certificate().checkValidity();
        id.certificate().verify(id.certificate().getPublicKey());
        assertEquals(3, id.certificate().getVersion());
        assertTrue(id.fingerprint().matches("[0-9a-f]{64}"));
        assertNotEquals(id.fingerprint(), TlsIdentity.generate().fingerprint(), "fresh each time");
    }

    @Test
    void onlyTheGuestPinnedToItCompletesTls() throws Exception {
        TlsIdentity id = TlsIdentity.generate();
        try (SSLServerSocket server = (SSLServerSocket) id.serverContext()
                .getServerSocketFactory()
                .createServerSocket(0, 5, InetAddress.getLoopbackAddress())) {
            CompletableFuture<Void> echo = CompletableFuture.runAsync(() -> {
                for (int i = 0; i < 2; i++) {
                    try (Socket s = server.accept()) {
                        InputStream in = s.getInputStream();
                        OutputStream out = s.getOutputStream();
                        int b = in.read();
                        if (b >= 0) {
                            out.write(b + 1);
                            out.flush();
                        }
                    } catch (Exception ignored) {
                        // the refused guest's connection fails on this side too
                    }
                }
            });
            try (SSLSocket ok = (SSLSocket) TlsIdentity.pinned(id.fingerprint())
                    .getSocketFactory()
                    .createSocket(InetAddress.getLoopbackAddress(), server.getLocalPort())) {
                ok.startHandshake();
                assertEquals("TLSv1.3", ok.getSession().getProtocol());
                ok.getOutputStream().write(41);
                ok.getOutputStream().flush();
                assertEquals(42, ok.getInputStream().read());
            }
            String other = TlsIdentity.generate().fingerprint();
            try (SSLSocket wrong = (SSLSocket) TlsIdentity.pinned(other)
                    .getSocketFactory()
                    .createSocket(InetAddress.getLoopbackAddress(), server.getLocalPort())) {
                assertThrows(SSLHandshakeException.class, wrong::startHandshake);
            }
            echo.get(30, TimeUnit.SECONDS);
        }
    }
}
