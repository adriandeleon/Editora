package com.editora.browser;

import java.io.IOException;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** The site rule (docs/ade-browser.md, "Which sites the agent may open", B5). */
class SiteRuleTest {

    @TempDir
    Path dir;

    private Path folder;

    /** What the user said, and what runs, in the chat the tests ask about. */
    private final Set<String> opened = new HashSet<>();

    private final Set<String> allowed = new HashSet<>();
    private final Set<String> denied = new HashSet<>();
    private final Set<String> running = new HashSet<>();
    private final List<String> scanned = new java.util.ArrayList<>();

    private final SiteRule.Known known = new SiteRule.Known() {
        @Override
        public boolean userOpened(String url) {
            return opened.stream().anyMatch(url::startsWith);
        }

        @Override
        public boolean allowed(String host) {
            return allowed.contains(host);
        }

        @Override
        public boolean denied(String host) {
            return denied.contains(host);
        }

        @Override
        public boolean runs(String host, int port) {
            scanned.add(host + ":" + port);
            return running.contains(host + ":" + port);
        }
    };

    @BeforeEach
    void setUp() throws IOException {
        folder = Files.createDirectories(dir.resolve("project")).toRealPath();
    }

    private SiteRule.Verdict check(String url) {
        return SiteRule.check(url, folder, known);
    }

    @Test
    void thisComputersOwnPagesAndAboutBlankOpenWithoutAsking() {
        for (String url : List.of(
                "http://localhost:5173/",
                "https://LOCALHOST/",
                "http://app.localhost:3000/x",
                "http://127.0.0.1:8080/",
                "http://127.1.2.3/",
                "http://[::1]:9000/",
                "http://localhost./",
                "about:blank")) {
            assertEquals(SiteRule.Kind.ALLOW, check(url).kind(), url);
        }
        assertTrue(scanned.isEmpty(), "nothing scanned for a page of this computer");
    }

    @Test
    void anyOtherHostIsAskedAboutByItsNameWithoutThePort() {
        SiteRule.Verdict v = check("https://Example.com:8443/a?b=1");
        assertEquals(SiteRule.Kind.ASK, v.kind());
        assertEquals("example.com", v.host());
        for (String url : List.of(
                "http://10.0.0.5/",
                "http://localhost.example.com/",
                "http://127.0.0.1.example.com/",
                "https://www.example.com./")) {
            assertEquals(SiteRule.Kind.ASK, check(url).kind(), url);
        }
        assertEquals("www.example.com", check("https://www.example.com./").host(), "without the final dot");
    }

    @Test
    void aHostAllowedIsAllowedOnAnyPortAndSchemeAndASubdomainIsAnotherHost() {
        allowed.add("example.com");
        assertEquals(SiteRule.Kind.ALLOW, check("http://example.com:8080/x").kind());
        assertEquals(SiteRule.Kind.ALLOW, check("https://example.com/").kind());
        assertEquals(SiteRule.Kind.ASK, check("https://www.example.com/").kind());
    }

    @Test
    void aDeniedHostIsRefusedUnlessTheUserOpenedItThemselves() {
        denied.add("example.com");
        allowed.add("example.com"); // a deny wins over an older allow
        SiteRule.Verdict v = check("https://example.com/");
        assertEquals(SiteRule.Kind.REFUSE, v.kind());
        assertTrue(v.why().contains("denied example.com") && v.why().contains("Do not ask again"), v.why());

        opened.add("https://example.com");
        assertEquals(SiteRule.Kind.ALLOW, check("https://example.com/").kind(), "the user's own address row");
    }

    @Test
    void thisComputersOtherAddressesOpenAtAPortAnAppInTheFolderListensOn() {
        running.add("192.168.1.5:5173");
        assertEquals(SiteRule.Kind.ALLOW, check("http://192.168.1.5:5173/").kind());
        assertEquals(SiteRule.Kind.ASK, check("http://192.168.1.5:22/").kind());
        assertEquals(SiteRule.Kind.ASK, check("https://192.168.1.5/").kind());
        assertEquals(List.of("192.168.1.5:5173", "192.168.1.5:22", "192.168.1.5:443"), scanned, "the default port");
    }

    @Test
    void theBrowsersOwnPagesAndOtherSchemesNeverOpen() {
        for (String url : List.of(
                "chrome://settings",
                "devtools://devtools/bundled/inspector.html",
                "view-source:http://localhost:5173/",
                "about:config",
                "javascript:alert(1)",
                "data:text/html,hi",
                "ftp://localhost/",
                "http://exa mple.com/",
                "http:///nohost")) {
            assertEquals(SiteRule.Kind.REFUSE, check(url).kind(), url);
        }
    }

    @Test
    void filesOpenOnlyInsideTheChatsFolderByTheirRealPath() throws Exception {
        Path inside = Files.writeString(folder.resolve("index.html"), "<p>hi");
        Path outside = Files.writeString(dir.resolve("secret.html"), "<p>no");
        assertEquals(SiteRule.Kind.ALLOW, check(inside.toUri().toString()).kind());
        assertEquals(
                SiteRule.Kind.ALLOW,
                check(folder.resolve("later.html").toUri().toString()).kind());
        assertTrue(check(outside.toUri().toString()).why().contains("not inside"));
        assertEquals(
                SiteRule.Kind.REFUSE, check(folder.toUri() + "../secret.html").kind());
        assertEquals(
                SiteRule.Kind.REFUSE, check("file://server/share/page.html").kind());
        assertTrue(SiteRule.check(inside.toUri().toString(), null, known).why().contains("no folder"));
        try {
            Path link = Files.createSymbolicLink(folder.resolve("escape.html"), outside);
            assertEquals(SiteRule.Kind.REFUSE, check(link.toUri().toString()).kind(), "a link out is out");
        } catch (UnsupportedOperationException | IOException noLinks) {
            // Windows without the right to make links: the rest holds
        }
    }

    /** A symbolic link at {@code at} to {@code to}; null where links cannot be made (Windows without the right). */
    private static Path link(Path at, Path to) {
        try {
            return Files.createSymbolicLink(at, to);
        } catch (UnsupportedOperationException | IOException | SecurityException noLinks) {
            return null;
        }
    }

    @Test
    void aFolderReachedThroughALinkHoldsItsFilesMadeOrNotByEitherName() throws Exception {
        // macOS names its temp folder /var/..., really /private/var/...; Windows by a short 8.3 name as well. A link
        // makes the same shape here: the folder and the address may each be spelled either way.
        Path real = Files.createDirectories(dir.resolve("real"));
        Path via = link(dir.resolve("via"), real);
        assumeTrue(via != null, "no symbolic links here");
        Files.writeString(real.resolve("index.html"), "<p>hi");
        for (Path chat : List.of(via, real)) {
            for (Path spelled : List.of(via, real)) {
                for (String name : List.of("index.html", "later.html", "new/later.html")) {
                    String url = spelled.resolve(name).toUri().toString();
                    assertEquals(
                            SiteRule.Kind.ALLOW,
                            SiteRule.check(url, chat, known).kind(),
                            url + " in a chat working in " + chat);
                }
            }
        }
    }

    @Test
    void aLinkInTheFolderThatLeadsOutIsOutEvenForAFileNotMadeYet() throws Exception {
        Path elsewhere = Files.createDirectories(dir.resolve("elsewhere"));
        Path docs = link(folder.resolve("docs"), elsewhere);
        assumeTrue(docs != null, "no symbolic links here");
        assertEquals(
                SiteRule.Kind.REFUSE,
                check(docs.resolve("later.html").toUri().toString()).kind(),
                "made later, it would be outside the folder");
        assertEquals(
                SiteRule.Kind.REFUSE,
                check(docs.resolve("deeper/later.html").toUri().toString()).kind());
        Path dangling = link(folder.resolve("dangling.html"), dir.resolve("made-later.html"));
        assertEquals(
                SiteRule.Kind.REFUSE,
                check(dangling.toUri().toString()).kind(),
                "a link to a file not made yet, outside");
        assertEquals(
                SiteRule.Kind.REFUSE,
                check(folder.toUri() + "docs/../../elsewhere/x.html").kind(),
                "climbing out through the link");
    }

    @Test
    void aHostIsKeyedInLowerCaseWithoutBracketsOrAFinalDot() {
        assertEquals("example.com", SiteRule.host(" Example.COM. "));
        assertEquals("::1", SiteRule.host("[::1]"));
        assertEquals("example.com", SiteRule.hostOf("https://EXAMPLE.com:8443/x"));
        assertNull(SiteRule.hostOf("file:///etc/passwd"));
        assertNull(SiteRule.hostOf("not a url"));
        assertTrue(SiteRule.loopback("[::1]"));
        assertFalse(SiteRule.loopback("localhost.example.com"));
    }

    @Test
    void thisComputersOwnAddressesAreKnownAndOthersAreNot() throws Exception {
        assertTrue(SiteRule.ownAddress(InetAddress.getLocalHost().getHostName()), "its host name");
        assertTrue(SiteRule.ownAddress("127.0.0.1"), "an interface's address");
        assertFalse(SiteRule.ownAddress("203.0.113.9"), "TEST-NET-3, nobody's");
        assertFalse(SiteRule.ownAddress("example.com"));
    }
}
