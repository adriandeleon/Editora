package com.editora.http;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import com.editora.i18n.Messages;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The overwrite policy of a {@code .http} response redirect. A {@code >>!} used to replace any file under the
 * request file's folder with whatever came back — a 404 page, half a download — keeping no copy and saying
 * nothing. It still replaces, but only with a complete successful response, only after the previous content
 * was offered to the guard (Local History), and every file written or refused is reported.
 */
class ResponseRedirectsTest {

    /**
     * The reports are checked against their English text: load it here. Without this the class passed only after
     * another test in the same JVM had loaded it, and failed when a shard ran it first (every report its raw key).
     */
    @BeforeAll
    static void english() {
        Messages.init("en");
    }

    @TempDir
    Path dir;

    private final List<String> written = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();
    private final List<Path> guarded = new ArrayList<>();

    private static List<HttpFile.Redirect> redirects(String request) {
        return HttpFile.parseRequest(request).redirects();
    }

    private ResponseRedirects.Guard guard(ResponseRedirects.Verdict verdict) {
        return target -> {
            guarded.add(target);
            try {
                return new ResponseRedirects.Decision(verdict, Files.readAllBytes(target));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        };
    }

    private void write(String operators, int status, String body, boolean truncated, ResponseRedirects.Guard guard) {
        ResponseRedirects.write(
                redirects("GET http://x.test/\n\n" + operators + "\n"),
                dir,
                status,
                body.getBytes(UTF_8),
                truncated,
                guard,
                written,
                warnings);
    }

    @Test
    void anErrorResponseNeverReplacesAnExistingFile() throws Exception {
        Path source = Files.createDirectories(dir.resolve("src")).resolve("Main.java");
        Files.writeString(source, "class Main {}");

        write(">>! src/Main.java", 404, "404 page not found", false, guard(ResponseRedirects.Verdict.KEPT_IN_HISTORY));

        assertEquals("class Main {}", Files.readString(source), "a 404 body must not replace the user's file");
        assertTrue(guarded.isEmpty(), "nothing is replaced, so nothing needs preserving");
        assertTrue(written.isEmpty());
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).contains("src/Main.java") && warnings.get(0).contains("404"), warnings.get(0));
    }

    @Test
    void anIncompleteResponseNeverReplacesAnExistingFile() throws Exception {
        Path out = Files.writeString(dir.resolve("data.json"), "{\"complete\":true}");

        write(">>! data.json", 200, "{\"compl", true, guard(ResponseRedirects.Verdict.KEPT_IN_HISTORY));

        assertEquals("{\"complete\":true}", Files.readString(out));
        assertTrue(written.isEmpty());
        assertTrue(warnings.get(0).contains("incomplete"), warnings.get(0));
    }

    @Test
    void aSuccessfulForcedRedirectReplacesOnlyAfterTheGuardPreservedTheFile() throws Exception {
        Path out = Files.writeString(dir.resolve("out.json"), "previous");

        write(">>! out.json", 200, "fresh", false, guard(ResponseRedirects.Verdict.KEPT_IN_HISTORY));

        assertEquals(List.of(out), guarded, "the guard sees the file before it is replaced");
        assertEquals("fresh", Files.readString(out));
        assertEquals(1, written.size());
        assertTrue(written.get(0).contains("out.json") && written.get(0).contains("Local History"), written.get(0));
        assertTrue(warnings.isEmpty(), warnings.toString());
        try (var files = Files.list(dir)) {
            assertEquals(List.of(out), files.toList(), "no staging file is left behind");
        }
    }

    @Test
    void theReportSaysWhenThePreviousVersionWasNotKept() throws Exception {
        Path out = Files.writeString(dir.resolve("out.bin"), "previous");

        write(">>! out.bin", 200, "fresh", false, guard(ResponseRedirects.Verdict.NOT_KEPT));

        assertEquals("fresh", Files.readString(out));
        assertTrue(written.get(0).contains("not kept"), written.get(0));
    }

    @Test
    void aRefusingGuardLeavesTheFileAlone() throws Exception {
        Path out = Files.writeString(dir.resolve("open.txt"), "on disk");

        write(">>! open.txt", 200, "fresh", false, guard(ResponseRedirects.Verdict.REFUSED_UNSAVED_CHANGES));
        write(">>! open.txt", 200, "fresh", false, guard(ResponseRedirects.Verdict.REFUSED_NOT_PRESERVED));
        write(">>! open.txt", 200, "fresh", false, target -> null);

        assertEquals("on disk", Files.readString(out));
        assertTrue(written.isEmpty());
        assertEquals(3, warnings.size());
        assertTrue(warnings.get(0).contains("unsaved changes"), warnings.get(0));
        assertTrue(warnings.get(1).contains("Local History"), warnings.get(1));
    }

    @Test
    void aFileThatChangedAfterItWasPreservedIsNotReplaced() throws Exception {
        Path out = Files.writeString(dir.resolve("racing.txt"), "captured");

        write(">>! racing.txt", 200, "fresh", false, target -> {
            ResponseRedirects.Decision decision = new ResponseRedirects.Decision(
                    ResponseRedirects.Verdict.KEPT_IN_HISTORY, "captured".getBytes(UTF_8));
            try {
                Files.writeString(target, "edited since the capture");
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return decision;
        });

        assertEquals("edited since the capture", Files.readString(out), "content nobody preserved is not replaced");
        assertTrue(written.isEmpty());
        assertTrue(warnings.get(0).contains("changed"), warnings.get(0));
    }

    @Test
    void aPlainRedirectCreatesAFileButNeverTouchesAnExistingOne() throws Exception {
        Path existing = Files.writeString(dir.resolve("kept.txt"), "kept");

        write(">> kept.txt\n>> new/created.txt", 200, "body", false, guard(ResponseRedirects.Verdict.KEPT_IN_HISTORY));

        assertEquals("kept", Files.readString(existing));
        assertEquals("body", Files.readString(dir.resolve("kept-1.txt")), "a taken name gets the next numbered copy");
        assertEquals("body", Files.readString(dir.resolve("new/created.txt")));
        assertTrue(guarded.isEmpty());
        assertEquals(2, written.size(), written.toString());
        assertTrue(written.get(0).startsWith("response saved to kept-1.txt")
                && written.get(0).contains("kept.txt"));
        assertEquals("response saved to new/created.txt", written.get(1));
        assertTrue(warnings.isEmpty(), warnings.toString());
    }

    @Test
    void numberedCopiesCountUpAndKeepTheExtensionAndFolder() throws Exception {
        Files.createDirectories(dir.resolve("out"));
        Files.writeString(dir.resolve("out/r.json"), "0");
        Files.writeString(dir.resolve("out/r-1.json"), "1");
        Files.writeString(dir.resolve("noext"), "x");

        write(">> out/r.json\n>> noext", 200, "new", false, null);

        assertEquals("new", Files.readString(dir.resolve("out/r-2.json")));
        assertEquals("1", Files.readString(dir.resolve("out/r-1.json")));
        assertEquals("new", Files.readString(dir.resolve("noext-1")));
        assertTrue(written.get(0).startsWith("response saved to out/r-2.json"), written.get(0));
    }

    @Test
    void variablesInTheTargetPathAreFilledInBeforeContainment() throws Exception {
        Map<String, String> vars = Map.of("out", "results", "id", "42", "up", "..");
        Function<String, String> sub = s -> HttpFixtures.substitute(s, vars, ZonedDateTime.now());
        ResponseRedirects.write(
                redirects("GET http://x.test/\n\n>> {{out}}/r-{{id}}.json\n>> {{up}}/escape.txt\n"),
                dir,
                200,
                "body".getBytes(UTF_8),
                false,
                null,
                written,
                warnings,
                sub,
                () -> false);

        assertEquals("body", Files.readString(dir.resolve("results/r-42.json")));
        assertFalse(Files.exists(dir.resolve("{{out}}")), "no literal {{out}} folder");
        assertEquals(List.of("response saved to results/r-42.json"), written);
        assertFalse(Files.exists(dir.resolveSibling("escape.txt")));
        assertTrue(warnings.get(0).contains("../escape.txt"), warnings.get(0));
    }

    @Test
    void aCancelledRunWritesNothingEvenWhenTheCancelArrivesDuringTheGuard() throws Exception {
        Path out = Files.writeString(dir.resolve("out.txt"), "previous");
        boolean[] cancelled = {false};
        ResponseRedirects.Guard slowGuard = target -> {
            cancelled[0] = true; // the user presses Cancel while Local History is recording
            return ResponseRedirects.Decision.of(ResponseRedirects.Verdict.NOT_KEPT);
        };
        ResponseRedirects.write(
                redirects("GET http://x.test/\n\n>>! out.txt\n>> fresh.txt\n"),
                dir,
                200,
                "new".getBytes(UTF_8),
                false,
                slowGuard,
                written,
                warnings,
                null,
                () -> cancelled[0]);

        assertEquals("previous", Files.readString(out));
        assertFalse(Files.exists(dir.resolve("fresh.txt")));
        assertTrue(written.isEmpty(), written.toString());
        assertEquals(2, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).contains("cancelled") && warnings.get(1).contains("cancelled"), warnings.toString());
    }

    @Test
    void aNewFileIsStillWrittenForAnErrorResponseAndTheBytesAreVerbatim() throws Exception {
        byte[] body = {0, (byte) 0xFF, 10, 13, (byte) 0x80};
        ResponseRedirects.write(
                redirects("GET http://x.test/\n\n>>! error.bin\n"), dir, 500, body, false, null, written, warnings);

        assertArrayEquals(body, Files.readAllBytes(dir.resolve("error.bin")), "nothing existed, so nothing is lost");
        assertEquals(List.of("response saved to error.bin"), written);
    }

    @Test
    void aTargetOutsideTheFolderIsReportedNotSilentlySkipped() throws Exception {
        Path outside = dir.resolveSibling("outside-" + dir.getFileName() + ".txt");
        try {
            write(">>! ../" + outside.getFileName(), 200, "body", false, null);

            assertFalse(Files.exists(outside));
            assertTrue(written.isEmpty());
            assertTrue(warnings.get(0).contains("inside the request file's folder"), warnings.get(0));
        } finally {
            Files.deleteIfExists(outside);
        }
    }

    @Test
    void withoutAGuardAForcedRedirectStillWorksAndSaysNothingWasKept() throws Exception {
        Path out = Files.writeString(dir.resolve("out.txt"), "previous");

        write(">>! out.txt", 201, "fresh", false, null);

        assertEquals("fresh", Files.readString(out));
        assertTrue(written.get(0).contains("not kept"), written.get(0));
    }

    @Test
    void anUnsavedRequestFileWritesNothing() {
        ResponseRedirects.write(
                redirects("GET http://x.test/\n\n>>! out.txt\n"),
                null,
                200,
                new byte[0],
                false,
                null,
                written,
                warnings);
        assertTrue(written.isEmpty() && warnings.isEmpty());
    }

    @Test
    void dotfilesKeepTheirLeadingDotsWhenNumbered() throws Exception {
        for (String name : List.of(".env", "..hidden", ".config.json", "notes.", "a.tar.gz")) {
            Files.writeString(dir.resolve(name), "taken");
        }
        write(">> .env\n>> ..hidden\n>> .config.json\n>> notes.\n>> a.tar.gz", 200, "new", false, null);
        for (String numbered : List.of(".env-1", "..hidden-1", ".config-1.json", "notes.-1", "a.tar-1.gz")) {
            assertEquals("new", Files.readString(dir.resolve(numbered)), numbered);
        }
        assertEquals(5, written.size(), written.toString());
    }

    @Test
    void aFolderPathOrAControlCharacterIsRefusedNotTurnedIntoAFile() throws Exception {
        Function<String, String> sub = s -> s.replace("{{name}}", "nl\n.json");
        ResponseRedirects.write(
                redirects("GET http://x.test/\n\n>> sub/\n>> {{name}}\n"),
                dir,
                200,
                "new".getBytes(UTF_8),
                false,
                null,
                written,
                warnings,
                sub,
                () -> false);
        assertTrue(written.isEmpty(), written.toString());
        assertFalse(Files.exists(dir.resolve("sub")), "no file named after the folder");
        try (var files = Files.list(dir)) {
            assertEquals(0, files.count(), "nothing was created");
        }
        assertEquals(2, warnings.size(), warnings.toString());
    }
}
