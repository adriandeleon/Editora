package com.editora.vfs;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.PublicKey;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.base.Os;
import org.apache.sshd.common.NamedResource;
import org.apache.sshd.common.config.keys.FilePasswordProvider;
import org.apache.sshd.common.config.keys.KeyUtils;
import org.apache.sshd.common.config.keys.PublicKeyEntry;
import org.apache.sshd.common.config.keys.PublicKeyEntryResolver;
import org.apache.sshd.common.signature.BuiltinSignatures;
import org.apache.sshd.common.signature.Signature;
import org.apache.sshd.common.util.security.SecurityUtils;
import org.jspecify.annotations.Nullable;

/**
 * The person's SSH keys as a way to say who they are, outside any SSH login: live collaboration's guests prove
 * they hold a key by signing the host's challenge with it, and the host checks the signature and shows the key's
 * fingerprint. Keys come from the SSH agent first ({@code ssh}'s order), then the default key files
 * ({@code ~/.ssh/id_ed25519}, {@code id_ecdsa}, {@code id_rsa}); a key file asks for its passphrase only when it
 * signs. Nothing here keeps a private key or a passphrase.
 *
 * <p>Only signature algorithms without SHA-1 are accepted: Ed25519, ECDSA on the NIST curves, RSA with SHA-256 or
 * SHA-512.
 */
public final class SshIdentities {

    private static final Logger LOG = Logger.getLogger(SshIdentities.class.getName());

    /** The signature algorithms a proof may use. */
    public static final Set<String> ALGORITHMS = Set.of(
            "ssh-ed25519",
            "ecdsa-sha2-nistp256",
            "ecdsa-sha2-nistp384",
            "ecdsa-sha2-nistp521",
            "rsa-sha2-256",
            "rsa-sha2-512");

    private static final List<String> DEFAULT_FILES = List.of("id_ed25519", "id_ecdsa", "id_rsa");

    private SshIdentities() {}

    /** Where a key is: in the agent, or in a private key file. */
    public enum Source {
        AGENT,
        FILE
    }

    /** One key the person can sign with. */
    public record Identity(
            PublicKey key,
            String comment,
            Source source,
            @Nullable Path file) {
        /** As {@code ssh-keygen -l} prints it: {@code SHA256:…}. */
        public String fingerprint() {
            return SshIdentities.fingerprint(key);
        }

        /** The OpenSSH one-line public key, without a comment. */
        public String openSsh() {
            return SshIdentities.encode(key);
        }
    }

    /** A signature: the algorithm and the signature bytes. */
    public record Signed(String algorithm, byte[] signature) {}

    /** Asks for a key file's passphrase; null cancels. */
    @FunctionalInterface
    public interface PassphraseAsk {
        @Nullable
        String passphrase(Path keyFile, int attempt);
    }

    /** The keys available now: the agent's, then the default key files' (whose public half is readable). */
    public static List<Identity> available() {
        Map<String, Identity> byKey = new LinkedHashMap<>();
        AgentLocation agent = agentLocation();
        if (agent != null) {
            try (AgentConnection c = AgentConnection.open(agent, null)) {
                for (Map.Entry<PublicKey, String> e : c.getIdentities()) {
                    if (algorithmFor(e.getKey()) != null) {
                        byKey.putIfAbsent(
                                encode(e.getKey()), new Identity(e.getKey(), e.getValue(), Source.AGENT, null));
                    }
                }
            } catch (IOException | RuntimeException e) {
                LOG.log(Level.FINE, "No SSH agent keys: " + e.getMessage());
            }
        }
        Path ssh = Path.of(System.getProperty("user.home", "")).resolve(".ssh");
        for (String name : DEFAULT_FILES) {
            Path file = ssh.resolve(name);
            Path pub = ssh.resolve(name + ".pub");
            if (!Files.isRegularFile(file) || !Files.isRegularFile(pub)) {
                continue;
            }
            try {
                String line = Files.readString(pub).strip();
                PublicKey key = decode(line);
                String[] parts = line.split("\\s+", 3);
                if (algorithmFor(key) != null) {
                    byKey.putIfAbsent(
                            encode(key), new Identity(key, parts.length > 2 ? parts[2] : name, Source.FILE, file));
                }
            } catch (IOException | GeneralSecurityException | RuntimeException e) {
                LOG.log(Level.FINE, "Skipping " + pub + ": " + e.getMessage());
            }
        }
        return List.copyOf(byKey.values());
    }

    /**
     * Signs {@code data} with {@code identity}: through the agent, or by loading its key file (asking
     * {@code ask} for a passphrase if the file is encrypted).
     *
     * @throws IOException if the agent refused, the file could not be read, or the passphrase was cancelled
     */
    public static Signed sign(Identity identity, byte[] data, PassphraseAsk ask) throws IOException {
        String algorithm = algorithmFor(identity.key());
        if (algorithm == null) {
            throw new IOException("this kind of key cannot sign a proof");
        }
        try {
            if (identity.source() == Source.AGENT) {
                AgentLocation agent = agentLocation();
                if (agent == null) {
                    throw new IOException("the SSH agent is gone");
                }
                try (AgentConnection c = AgentConnection.open(agent, null)) {
                    Map.Entry<String, byte[]> signed = c.sign(null, identity.key(), algorithm, data);
                    return new Signed(signed.getKey(), signed.getValue());
                }
            }
            Path file = identity.file();
            if (file == null) {
                throw new IOException("no key file");
            }
            KeyPair pair = load(file, identity.key(), ask);
            Signature signer = signatureFor(algorithm).get();
            signer.initSigner(null, pair.getPrivate());
            signer.update(null, data);
            return new Signed(algorithm, signer.sign(null));
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("could not sign with the key: " + e.getMessage(), e);
        }
    }

    /**
     * Whether {@code signature} is {@code publicKey}'s signature over {@code data} with {@code algorithm}, one of
     * {@link #ALGORITHMS} matching the key's type. False for anything malformed.
     */
    public static boolean verify(String publicKey, String algorithm, byte[] signature, byte[] data) {
        try {
            PublicKey key = decode(publicKey);
            String expected = algorithmFor(key);
            boolean rsa = "rsa-sha2-256".equals(expected);
            if (!ALGORITHMS.contains(algorithm)
                    || !(algorithm.equals(expected) || (rsa && algorithm.equals("rsa-sha2-512")))) {
                return false;
            }
            Signature verifier = signatureFor(algorithm).get();
            verifier.initVerifier(null, key);
            verifier.update(null, data);
            return verifier.verify(null, signature);
        } catch (Exception e) {
            return false;
        }
    }

    /** As {@code ssh-keygen -l} prints it: {@code SHA256:…}. */
    public static String fingerprint(PublicKey key) {
        return KeyUtils.getFingerPrint(key);
    }

    /** The fingerprint of an OpenSSH one-line public key; throws if it is not one. */
    public static String fingerprint(String publicKey) throws GeneralSecurityException, IOException {
        return fingerprint(decode(publicKey));
    }

    /** {@code key} as an OpenSSH one-line public key, without a comment. */
    public static String encode(PublicKey key) {
        return PublicKeyEntry.toString(key);
    }

    /** An OpenSSH one-line public key (a comment after it is allowed) as a key. */
    public static PublicKey decode(String line) throws GeneralSecurityException, IOException {
        PublicKeyEntry entry = PublicKeyEntry.parsePublicKeyEntry(line.strip());
        PublicKey key = entry.resolvePublicKey(null, Collections.emptyMap(), PublicKeyEntryResolver.FAILING);
        if (key == null) {
            throw new GeneralSecurityException("not a public key");
        }
        return key;
    }

    /** The algorithm a proof with {@code key} uses, or null for a kind of key not accepted (DSA, security keys). */
    static @Nullable String algorithmFor(PublicKey key) {
        String type = KeyUtils.getKeyType(key);
        if (type == null) {
            return null;
        }
        return switch (type) {
            case "ssh-rsa" -> "rsa-sha2-256";
            case "ssh-ed25519", "ecdsa-sha2-nistp256", "ecdsa-sha2-nistp384", "ecdsa-sha2-nistp521" -> type;
            default -> null;
        };
    }

    private static Supplier<Signature> signatureFor(String algorithm) {
        BuiltinSignatures b = BuiltinSignatures.fromFactoryName(algorithm);
        if (b == null || !b.isSupported()) {
            throw new IllegalArgumentException("unsupported signature " + algorithm);
        }
        return b::create;
    }

    private static KeyPair load(Path file, PublicKey wanted, PassphraseAsk ask)
            throws IOException, GeneralSecurityException {
        int[] attempt = {0};
        FilePasswordProvider provider = (session, resource, retry) -> {
            String p = ask.passphrase(file, attempt[0]++);
            if (p == null) {
                throw new IOException("cancelled");
            }
            return p;
        };
        List<KeyPair> pairs = new ArrayList<>();
        try (InputStream in = Files.newInputStream(file)) {
            for (KeyPair p :
                    SecurityUtils.loadKeyPairIdentities(null, NamedResource.ofName(file.toString()), in, provider)) {
                pairs.add(p);
            }
        }
        for (KeyPair p : pairs) {
            if (KeyUtils.compareKeys(p.getPublic(), wanted)) {
                return p;
            }
        }
        throw new IOException("the key file holds another key than its .pub file");
    }

    private static @Nullable AgentLocation agentLocation() {
        return AgentLocation.find(
                "",
                System.getenv(),
                Os.isWindows(),
                Path.of(System.getProperty("user.home", "")),
                System.getProperty("user.name", ""));
    }
}
