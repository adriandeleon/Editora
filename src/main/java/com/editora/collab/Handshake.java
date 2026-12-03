package com.editora.collab;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.regex.Pattern;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * The messages that open a connection, before any {@link CollabMessage}: who the guest is, and the proof of it.
 *
 * <ol>
 *   <li>Guest → host {@link Hello}: protocol version, display name, SSH public key (OpenSSH one-line form), and
 *       either an invitation token or, coming back after a dropped connection, the resume secret its first
 *       {@link Welcome} gave it.
 *   <li>Host → guest {@link Challenge}: 32 fresh random bytes, and the host's name.
 *   <li>Guest → host {@link Proof}: a signature by that SSH key over {@link #proofData} — the nonce, the host's
 *       certificate fingerprint and the guest's name and key. Signing the certificate fingerprint ties the proof
 *       to this TLS connection's host, so a proof cannot be relayed to another one.
 *   <li>Host → guest {@link Welcome} (the peer id the host gave it, its role, the shared document, a resume
 *       secret) or {@link Refused} (why). After a Welcome, the stream carries {@link CollabMessage}s.
 * </ol>
 *
 * <p>Read strictly, like {@link CollabCodec}: what arrives comes from another machine.
 */
public sealed interface Handshake {

    /** The protocol version this build speaks. */
    int PROTOCOL = 1;

    /** Roles: an editor's edits are applied; a viewer only watches. */
    String EDITOR = "editor";

    String VIEWER = "viewer";

    record Hello(
            int protocol,
            String name,
            String publicKey,
            @Nullable String token,
            @Nullable String resume) implements Handshake {}

    record Challenge(String nonce, String hostName) implements Handshake {}

    record Proof(String algorithm, String signature) implements Handshake {}

    /**
     * The guest is in: the name the host gave it, its role, what is shared — a project's name when {@code project},
     * else the one shared file's document id — and the secret to come back with after a dropped connection.
     */
    record Welcome(String peer, String role, String doc, boolean project, String resume, boolean resumed)
            implements Handshake {}

    /** Why a join was refused: one of the {@code REFUSED_*} codes. */
    record Refused(String reason) implements Handshake {}

    String REFUSED_VERSION = "version";
    String REFUSED_TOKEN = "token";
    String REFUSED_PROOF = "proof";
    String REFUSED_BY_HOST = "host";
    String REFUSED_BUSY = "busy";
    String REFUSED_TIMEOUT = "timeout";
    String REFUSED_ENDED = "ended";

    /** The longest public key line accepted (an RSA-16384 key is about 2.8 KB). */
    int MAX_KEY = 8_192;

    Pattern BASE64 = Pattern.compile("[A-Za-z0-9+/=_-]{1,8192}");
    ObjectMapper MAPPER = new ObjectMapper();

    /**
     * What the guest signs: a domain label, the nonce, the host's certificate fingerprint, the guest's name and
     * public key, each length-prefixed so no two different tuples give the same bytes.
     */
    static byte[] proofData(byte[] nonce, String certFingerprint, String name, String publicKey) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : new byte[][] {
            "editora-collab-proof-v1".getBytes(StandardCharsets.US_ASCII),
            nonce,
            certFingerprint.getBytes(StandardCharsets.US_ASCII),
            name.getBytes(StandardCharsets.UTF_8),
            publicKey.getBytes(StandardCharsets.US_ASCII)
        }) {
            int n = part.length;
            out.write(n >>> 24);
            out.write(n >>> 16);
            out.write(n >>> 8);
            out.write(n);
            out.writeBytes(part);
        }
        return out.toByteArray();
    }

    static String encode(Handshake m) {
        ObjectNode o = MAPPER.createObjectNode();
        switch (m) {
            case Hello h -> {
                o.put("t", "hello").put("v", h.protocol()).put("name", h.name()).put("key", h.publicKey());
                if (h.token() != null) {
                    o.put("token", h.token());
                }
                if (h.resume() != null) {
                    o.put("resume", h.resume());
                }
            }
            case Challenge c -> o.put("t", "challenge").put("nonce", c.nonce()).put("host", c.hostName());
            case Proof p -> o.put("t", "proof").put("alg", p.algorithm()).put("sig", p.signature());
            case Welcome w ->
                o.put("t", "welcome")
                        .put("peer", w.peer())
                        .put("role", w.role())
                        .put("d", w.doc())
                        .put("project", w.project())
                        .put("resume", w.resume())
                        .put("resumed", w.resumed());
            case Refused r -> o.put("t", "refused").put("reason", r.reason());
        }
        try {
            return MAPPER.writeValueAsString(o);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    static Handshake decode(String json) throws CollabCodec.MalformedMessageException {
        JsonNode o;
        try {
            o = MAPPER.readTree(json);
        } catch (JsonProcessingException e) {
            throw new CollabCodec.MalformedMessageException("not JSON");
        }
        if (o == null || !o.isObject()) {
            throw new CollabCodec.MalformedMessageException("not a JSON object");
        }
        String type = text(o, "t", 16, false);
        return switch (type) {
            case "hello" -> {
                JsonNode v = o.get("v");
                if (v == null || !v.isInt()) {
                    throw new CollabCodec.MalformedMessageException("no protocol version");
                }
                String token = optional(o, "token", 64);
                String resume = optional(o, "resume", 64);
                if ((token == null) == (resume == null)) {
                    throw new CollabCodec.MalformedMessageException("a hello has a token or a resume secret");
                }
                yield new Hello(
                        v.intValue(),
                        text(o, "name", CollabMessage.MAX_ID, false),
                        text(o, "key", MAX_KEY, false),
                        token,
                        resume);
            }
            case "challenge" -> new Challenge(base64(o, "nonce"), text(o, "host", CollabMessage.MAX_ID, false));
            case "proof" -> new Proof(text(o, "alg", 64, false), base64(o, "sig"));
            case "welcome" -> {
                JsonNode resumed = o.get("resumed");
                JsonNode project = o.get("project");
                if (resumed == null || !resumed.isBoolean() || project == null || !project.isBoolean()) {
                    throw new CollabCodec.MalformedMessageException("no resumed or project flag");
                }
                String role = text(o, "role", 16, false);
                if (!role.equals(EDITOR) && !role.equals(VIEWER)) {
                    throw new CollabCodec.MalformedMessageException("no such role: " + role);
                }
                yield new Welcome(
                        text(o, "peer", CollabMessage.MAX_ID, false),
                        role,
                        text(o, "d", CollabMessage.MAX_ID, false),
                        project.booleanValue(),
                        base64(o, "resume"),
                        resumed.booleanValue());
            }
            case "refused" -> new Refused(text(o, "reason", 32, false));
            default -> throw new CollabCodec.MalformedMessageException("unknown handshake message " + type);
        };
    }

    private static @Nullable String optional(JsonNode o, String field, int max)
            throws CollabCodec.MalformedMessageException {
        JsonNode n = o.get(field);
        if (n == null || n.isNull()) {
            return null;
        }
        return text(o, field, max, false);
    }

    private static String base64(JsonNode o, String field) throws CollabCodec.MalformedMessageException {
        String s = text(o, field, 8_192, false);
        if (!BASE64.matcher(s).matches()) {
            throw new CollabCodec.MalformedMessageException(field + " is not base64");
        }
        return s;
    }

    private static String text(JsonNode o, String field, int max, boolean blankOk)
            throws CollabCodec.MalformedMessageException {
        JsonNode n = o.get(field);
        if (n == null || !n.isTextual()) {
            throw new CollabCodec.MalformedMessageException(field + " is not a string");
        }
        String s = n.textValue();
        if (s.length() > max || (!blankOk && s.isBlank())) {
            throw new CollabCodec.MalformedMessageException(field + " is empty or too long");
        }
        return s;
    }

    /** {@code bytes} as standard base64. */
    static String b64(byte[] bytes) {
        return Base64.getEncoder().encodeToString(bytes);
    }

    /** Standard base64 back to bytes. */
    static byte[] unb64(String s) throws CollabCodec.MalformedMessageException {
        try {
            return Base64.getDecoder().decode(s);
        } catch (IllegalArgumentException e) {
            throw new CollabCodec.MalformedMessageException("not base64");
        }
    }
}
