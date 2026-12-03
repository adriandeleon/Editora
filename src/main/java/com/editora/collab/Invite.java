package com.editora.collab;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * An invitation to a host's session, as a link the host copies and sends:
 * {@code editora://collab/join?h=<host>&p=<port>&fp=<certificate sha-256>&t=<token>&n=<host's name>}.
 *
 * <p>The certificate fingerprint pins the host: the guest's TLS connection is accepted only if the host presents
 * exactly that certificate, so whoever forwards or intercepts the connection cannot stand in for it. The token is
 * single-use and expires ({@link InviteBook}). Everything in a link is checked here, strictly, before anything
 * connects: it may have been pasted from anywhere.
 */
public record Invite(String host, int port, String certFingerprint, String token, String hostName) {

    private static final String PREFIX = "editora://collab/join?";
    /** Hex SHA-256: 64 lowercase hex digits. */
    private static final Pattern FINGERPRINT = Pattern.compile("[0-9a-f]{64}");
    /** URL-safe base64 of at least 16 random bytes. */
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{22,64}");
    /** A host name, an IPv4 address, or an IPv6 address in brackets. */
    private static final Pattern HOST = Pattern.compile("[A-Za-z0-9.-]{1,253}|\\[[0-9A-Fa-f:.]{2,45}]");

    public Invite {
        if (!HOST.matcher(host).matches()) {
            throw new IllegalArgumentException("not a host: " + host);
        }
        if (port < 1 || port > 65_535) {
            throw new IllegalArgumentException("not a port: " + port);
        }
        if (!FINGERPRINT.matcher(certFingerprint).matches()) {
            throw new IllegalArgumentException("not a certificate fingerprint");
        }
        if (!TOKEN.matcher(token).matches()) {
            throw new IllegalArgumentException("not an invitation token");
        }
        if (hostName.isBlank() || hostName.length() > CollabMessage.MAX_ID) {
            throw new IllegalArgumentException("no host name");
        }
    }

    /** The link to send. */
    public String toLink() {
        return PREFIX + "h=" + enc(host) + "&p=" + port + "&fp=" + certFingerprint + "&t=" + token + "&n="
                + enc(hostName);
    }

    /**
     * Reads a link (surrounding white space allowed, as a paste brings it).
     *
     * @throws IllegalArgumentException if it is not a complete, well-formed invitation
     */
    public static Invite parse(String link) {
        String s = link.strip();
        if (!s.startsWith(PREFIX) || s.length() > 4_096) {
            throw new IllegalArgumentException("not an Editora invitation link");
        }
        try {
            new URI(s); // well-formed as a whole
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("not a well-formed link", e);
        }
        Map<String, String> q = new LinkedHashMap<>();
        for (String pair : s.substring(PREFIX.length()).split("&")) {
            int eq = pair.indexOf('=');
            if (eq <= 0) {
                throw new IllegalArgumentException("a malformed part: " + pair);
            }
            String key = pair.substring(0, eq);
            if (q.put(key, URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8)) != null) {
                throw new IllegalArgumentException("a part given twice: " + key);
            }
        }
        int port;
        try {
            port = Integer.parseInt(part(q, "p"));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("not a port: " + q.get("p"), e);
        }
        return new Invite(part(q, "h"), port, part(q, "fp"), part(q, "t"), part(q, "n"));
    }

    private static String part(Map<String, String> q, String key) {
        String v = q.get(key);
        if (v == null) {
            throw new IllegalArgumentException("the link has no " + key);
        }
        return v;
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
