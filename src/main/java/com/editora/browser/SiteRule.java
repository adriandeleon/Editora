package com.editora.browser;

import java.io.IOException;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Locale;

import com.editora.io.PathContainment;
import org.jspecify.annotations.Nullable;

/**
 * Which addresses a chat's agent may open in its browser tab (docs/ade-browser.md, "Which sites the agent may open",
 * B5).
 *
 * <ul>
 *   <li><b>Without asking:</b> this computer's own pages (loopback: {@code localhost} and names under it, {@code
 *       127.x.x.x}, {@code [::1]}), this computer's other addresses at a port an app in the chat's folder listens on
 *       (the Running section's ports), {@code about:blank}, files inside the chat's folder (by their real path), the
 *       sites the user opened in the tab from the Preview pane's address row, and the hosts the user allowed for the
 *       chat.
 *   <li><b>Asked once per host per chat:</b> any other {@code http} or {@code https} host. The user answers on a
 *       card in the chat's transcript: Allow once (this page), Allow for this chat, or Deny.
 *   <li><b>Never:</b> a host the user denied for the chat, a file outside the chat's folder (or any file in a chat
 *       with no folder), and every other scheme: {@code chrome:}, {@code devtools:}, {@code view-source:}, {@code
 *       data:}, {@code javascript:} and the browser's other pages.
 * </ul>
 *
 * <p>A host is its name in lower case, without the port: {@code example.com} allowed means any page of {@code
 * example.com}, by {@code http} or {@code https} and on any port, and nothing of {@code www.example.com}.
 */
final class SiteRule {

    private SiteRule() {}

    /** What the rule says of an address. */
    enum Kind {
        ALLOW,
        ASK,
        REFUSE
    }

    /** The rule's answer: allowed, or the host to ask about, or why not (in words for the agent). */
    record Verdict(Kind kind, @Nullable String host, String why) {
        static final Verdict ALLOWED = new Verdict(Kind.ALLOW, null, "");

        static Verdict ask(String host) {
            return new Verdict(Kind.ASK, host, "");
        }

        static Verdict refuse(String why) {
            return new Verdict(Kind.REFUSE, null, why);
        }
    }

    /** What a chat's tab knows of sites: what the user said, and what runs in the chat's folder. */
    interface Known {
        /** The user opened {@code url}'s site in the tab from the address row. */
        boolean userOpened(String url);

        /** The user allowed {@code host} for the chat, or once for the page the tab is on. */
        boolean allowed(String host);

        /** The user denied {@code host} for the chat. */
        boolean denied(String host);

        /**
         * Whether {@code host} is one of this computer's own addresses and an app in the chat's folder listens on
         * {@code port}. Called only for a host none of the above settles; may block.
         */
        boolean runs(String host, int port);
    }

    /** What every refusal of a file ends with. */
    static final String FILES = "The browser tools open files only inside this chat's folder.";

    /** What the rule says of opening {@code url} in a chat working in {@code folder} (null: none). */
    static Verdict check(String url, @Nullable Path folder, Known known) {
        URI u;
        try {
            u = new URI(url.strip());
        } catch (URISyntaxException e) {
            return Verdict.refuse("Not an address: " + url + ".");
        }
        String scheme = u.getScheme() == null ? "" : u.getScheme().toLowerCase(Locale.ROOT);
        switch (scheme) {
            case "http", "https" -> {
                String host = u.getHost() == null ? null : host(u.getHost());
                if (host == null || host.isEmpty()) {
                    return Verdict.refuse("Not an address: " + url + ".");
                }
                if (loopback(host) || known.userOpened(url)) {
                    return Verdict.ALLOWED;
                }
                if (known.denied(host)) {
                    return Verdict.refuse("The user denied " + host + " for this chat: its pages do not load in this"
                            + " chat's tab. Do not ask again; tell the user if you need it.");
                }
                if (known.allowed(host)) {
                    return Verdict.ALLOWED;
                }
                int port = u.getPort() >= 0 ? u.getPort() : scheme.equals("https") ? 443 : 80;
                if (known.runs(host, port)) {
                    return Verdict.ALLOWED;
                }
                return Verdict.ask(host);
            }
            case "file" -> {
                if (folder == null) {
                    return Verdict.refuse(url + " is a file, and this chat has no folder of its own. " + FILES);
                }
                try {
                    // Both sides by their real path, a file not made yet by its nearest folder that is: the folder may
                    // be reached through a link (macOS: /var is /private/var; Windows: a short 8.3 name), and a link in
                    // it may lead out, to a file there or to one made there later.
                    if (PathContainment.isWithin(folder, Path.of(u))) {
                        return Verdict.ALLOWED;
                    }
                } catch (IllegalArgumentException | java.nio.file.FileSystemNotFoundException | SecurityException e) {
                    // not a file path this computer has: refused below
                }
                return Verdict.refuse(url + " is not inside this chat's folder (" + folder + "). " + FILES);
            }
            case "about" -> {
                return url.strip().equalsIgnoreCase("about:blank")
                        ? Verdict.ALLOWED
                        : Verdict.refuse(
                                url + " is one of the browser's own pages, which the browser tools never open.");
            }
            default -> {
                return Verdict.refuse(url + " is not a web page or a file: the browser tools open only http, https"
                        + " and file addresses.");
            }
        }
    }

    /** {@code host} as the rule keys it: lower case, without brackets or a final dot. */
    static String host(String host) {
        String h = host.strip().toLowerCase(Locale.ROOT);
        if (h.startsWith("[") && h.endsWith("]")) {
            h = h.substring(1, h.length() - 1);
        }
        if (h.endsWith(".")) {
            h = h.substring(0, h.length() - 1);
        }
        return h;
    }

    /** {@code url}'s host as the rule keys it, for http and https; else null. */
    static @Nullable String hostOf(String url) {
        try {
            URI u = new URI(url.strip());
            String scheme = u.getScheme() == null ? "" : u.getScheme().toLowerCase(Locale.ROOT);
            if (u.getHost() == null || !(scheme.equals("http") || scheme.equals("https"))) {
                return null;
            }
            return host(u.getHost());
        } catch (URISyntaxException e) {
            return null;
        }
    }

    /** Whether {@code host} is this computer: {@code localhost} or a name under it, {@code 127.x.x.x}, {@code ::1}. */
    static boolean loopback(String host) {
        String h = host(host);
        return h.equals("localhost")
                || h.endsWith(".localhost")
                || h.equals("::1")
                || h.equals("0:0:0:0:0:0:0:1")
                || h.matches("127\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}");
    }

    /**
     * Whether {@code host} names this computer by another address than loopback: one of its network interfaces'
     * addresses, written as an address, or its host name ({@code name} or {@code name.local}). Looks nothing up: a
     * name is compared, never resolved.
     */
    static boolean ownAddress(String host) {
        String h = host(host);
        try {
            String name = InetAddress.getLocalHost().getHostName().toLowerCase(Locale.ROOT);
            if (h.equals(name) || h.equals(name + ".local")) {
                return true;
            }
        } catch (IOException e) {
            // no host name: only the addresses below
        }
        try {
            for (NetworkInterface nic : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                for (InetAddress a : Collections.list(nic.getInetAddresses())) {
                    String text = a.getHostAddress().toLowerCase(Locale.ROOT);
                    int zone = text.indexOf('%');
                    if ((zone >= 0 ? text.substring(0, zone) : text).equals(h)) {
                        return true;
                    }
                }
            }
        } catch (SocketException | RuntimeException e) {
            return false;
        }
        return false;
    }
}
