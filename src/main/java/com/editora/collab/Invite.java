package com.editora.collab;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * An invitation to a host's session, as a link the host copies and sends:
 * {@code editora://collab/join?h=<host>&p=<port>&fp=<certificate sha-256>&t=<token>&n=<host's name>}, and for
 * one through an SSH host both people can log in to, {@code &r=<ssh host>[:<ssh port>]} — then {@code h} and
 * {@code p} are where the session is reached on that machine.
 *
 * <p>The certificate fingerprint pins the host: the guest's TLS connection is accepted only if the host presents
 * exactly that certificate, so whoever forwards or intercepts the connection cannot stand in for it. The token is
 * single-use and expires ({@link InviteBook}). Everything in a link is checked here, strictly, before anything
 * connects: it may have been pasted from anywhere.
 */
public record Invite(
        String host,
        int port,
        String certFingerprint,
        String token,
        String hostName,
        @Nullable String relay) {

    private static final String PREFIX = "editora://collab/join?";
    /** Hex SHA-256: 64 lowercase hex digits. */
    private static final Pattern FINGERPRINT = Pattern.compile("[0-9a-f]{64}");
    /** URL-safe base64 of at least 16 random bytes. */
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{22,64}");
    /** A host name, an IPv4 address, or an IPv6 address in brackets. */
    private static final Pattern HOST = Pattern.compile("[A-Za-z0-9.-]{1,253}|\\[[0-9A-Fa-f:.]{2,45}]");

    /** An SSH host to go through: a name (or a {@code Host} of the guest's {@code ~/.ssh/config}), an optional port. */
    private static final Pattern RELAY =
            Pattern.compile("(?:[A-Za-z0-9_][A-Za-z0-9._-]{0,252}|\\[[0-9A-Fa-f:.]{2,45}])(?::[0-9]{1,5})?");

    /** A direct invitation: {@code host} and {@code port} are where the host listens. */
    public Invite(String host, int port, String certFingerprint, String token, String hostName) {
        this(host, port, certFingerprint, token, hostName, null);
    }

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
        if (relay != null && (!RELAY.matcher(relay).matches() || relayPortOf(relay) < 0)) {
            throw new IllegalArgumentException("not an SSH host: " + relay);
        }
    }

    /**
     * The same invitation through SSH host {@code relay}: the host's session is reached at {@code port} on that
     * machine's loopback interface, which the host's own SSH login there forwards to it.
     */
    public Invite throughRelay(String relay, int port) {
        return new Invite("127.0.0.1", port, certFingerprint, token, hostName, relay);
    }

    /** The same invitation reached at {@code port} on this machine: a guest's end of its SSH forward to the relay. */
    public Invite atLocalPort(int port) {
        return new Invite("127.0.0.1", port, certFingerprint, token, hostName, null);
    }

    /** The relay's SSH host name, without its port. */
    public @Nullable String relayHost() {
        String r = relay;
        if (r == null) {
            return null;
        }
        int colon = r.lastIndexOf(':');
        return colon > 0 && !r.endsWith("]") ? r.substring(0, colon) : r;
    }

    /** The relay's SSH port, or 0 for the default. */
    public int relayPort() {
        String r = relay;
        return r == null ? 0 : relayPortOf(r);
    }

    /** The port in an SSH host spec: 0 when it names none, -1 when it is out of range. */
    private static int relayPortOf(String r) {
        int colon = r.lastIndexOf(':');
        if (colon <= 0 || r.endsWith("]")) {
            return 0;
        }
        int port = Integer.parseInt(r.substring(colon + 1)); // digits only, by RELAY
        return port >= 1 && port <= 65_535 ? port : -1;
    }

    /** The link to send. */
    public String toLink() {
        return PREFIX + "h=" + enc(host) + "&p=" + port + "&fp=" + certFingerprint + "&t=" + token + "&n="
                + enc(hostName) + (relay == null ? "" : "&r=" + enc(relay));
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
        return new Invite(part(q, "h"), port, part(q, "fp"), part(q, "t"), part(q, "n"), q.get("r"));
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
