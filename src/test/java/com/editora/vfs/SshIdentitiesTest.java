package com.editora.vfs;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.util.List;

import org.apache.sshd.common.config.keys.writer.openssh.OpenSSHKeyEncryptionContext;
import org.apache.sshd.common.config.keys.writer.openssh.OpenSSHKeyPairResourceWriter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Signing with SSH key files and checking the signatures, as live collaboration's guests and hosts do: Ed25519,
 * ECDSA and RSA keys written in OpenSSH's own format (one with a passphrase), fingerprints as {@code ssh-keygen -l}
 * prints them, and refusals of a wrong key, wrong data, a SHA-1 RSA signature and malformed input.
 */
class SshIdentitiesTest {

    @TempDir
    Path dir;

    private static KeyPair pair(String kind) throws Exception {
        return switch (kind) {
            case "ed25519" ->
                KeyPairGenerator.getInstance("Ed25519", new org.bouncycastle.jce.provider.BouncyCastleProvider())
                        .generateKeyPair(); // MINA works with BouncyCastle's Ed25519 keys
            case "ecdsa" -> {
                KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
                g.initialize(new ECGenParameterSpec("secp256r1"));
                yield g.generateKeyPair();
            }
            default -> {
                KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
                g.initialize(2048);
                yield g.generateKeyPair();
            }
        };
    }

    /** Writes {@code pair} as {@code ~/.ssh}-style files and returns the identity for it. */
    private SshIdentities.Identity file(String name, KeyPair pair, String passphrase) throws Exception {
        Path key = dir.resolve(name);
        OpenSSHKeyEncryptionContext enc = null;
        if (passphrase != null) {
            enc = new OpenSSHKeyEncryptionContext();
            enc.setCipherName("AES");
            enc.setCipherType("256");
            enc.setPassword(passphrase);
            enc.setKdfRounds(4);
        }
        try (OutputStream out = Files.newOutputStream(key)) {
            OpenSSHKeyPairResourceWriter.INSTANCE.writePrivateKey(pair, "ana@laptop", enc, out);
        }
        Files.writeString(dir.resolve(name + ".pub"), SshIdentities.encode(pair.getPublic()) + " ana@laptop\n");
        return new SshIdentities.Identity(pair.getPublic(), "ana@laptop", SshIdentities.Source.FILE, key);
    }

    @Test
    void eachKindOfKeySignsAndItsSignatureChecks() throws Exception {
        byte[] data = "the host's challenge".getBytes(StandardCharsets.UTF_8);
        for (String kind : List.of("ed25519", "ecdsa", "rsa")) {
            KeyPair p = pair(kind);
            SshIdentities.Identity id = file("id_" + kind, p, null);
            SshIdentities.Signed s = SshIdentities.sign(id, data, (f, n) -> null);
            assertTrue(SshIdentities.ALGORITHMS.contains(s.algorithm()), kind + ": " + s.algorithm());
            assertTrue(SshIdentities.verify(id.openSsh(), s.algorithm(), s.signature(), data), kind);
            assertFalse(SshIdentities.verify(id.openSsh(), s.algorithm(), s.signature(), "other".getBytes()), kind);
            String other = SshIdentities.encode(pair(kind).getPublic());
            assertFalse(SshIdentities.verify(other, s.algorithm(), s.signature(), data), kind + ": another key");
            assertTrue(id.fingerprint().startsWith("SHA256:"), id.fingerprint());
            assertEquals(id.fingerprint(), SshIdentities.fingerprint(id.openSsh() + " a comment"));
        }
    }

    @Test
    void anEncryptedKeyAsksForItsPassphrase() throws Exception {
        SshIdentities.Identity id = file("id_ed25519", pair("ed25519"), "correct horse");
        byte[] data = {1, 2, 3};
        int[] asked = {0};
        SshIdentities.Signed s = SshIdentities.sign(id, data, (f, attempt) -> {
            asked[0]++;
            return "correct horse";
        });
        assertTrue(asked[0] >= 1);
        assertTrue(SshIdentities.verify(id.openSsh(), s.algorithm(), s.signature(), data));
        assertThrows(java.io.IOException.class, () -> SshIdentities.sign(id, data, (f, attempt) -> null), "cancelled");
    }

    @Test
    void sha1AndMalformedInputAreRefused() throws Exception {
        SshIdentities.Identity id = file("id_rsa", pair("rsa"), null);
        byte[] data = {7};
        SshIdentities.Signed s = SshIdentities.sign(id, data, (f, n) -> null);
        assertEquals("rsa-sha2-256", s.algorithm(), "RSA signs with SHA-256, never SHA-1");
        assertFalse(SshIdentities.verify(id.openSsh(), "ssh-rsa", s.signature(), data), "SHA-1 is not accepted");
        assertFalse(SshIdentities.verify("not a key", "ssh-ed25519", s.signature(), data));
        assertFalse(SshIdentities.verify(id.openSsh(), "rsa-sha2-256", new byte[] {1, 2}, data));
        assertFalse(
                SshIdentities.verify(id.openSsh(), "ssh-ed25519", s.signature(), data), "wrong algorithm for the key");
    }
}
