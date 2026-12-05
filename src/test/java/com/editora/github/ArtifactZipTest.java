package com.editora.github;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** A downloaded artifacts archive is unpacked into its folder, and never anywhere else. */
class ArtifactZipTest {

    /** Writes a zip of {@code entries} (a name ending in {@code /} is a folder) to {@code zip}. */
    static Path zip(Path zip, Map<String, String> entries) throws IOException {
        try (OutputStream out = Files.newOutputStream(zip);
                ZipOutputStream z = new ZipOutputStream(out)) {
            for (Map.Entry<String, String> e : entries.entrySet()) {
                z.putNextEntry(new ZipEntry(e.getKey()));
                if (!e.getKey().endsWith("/")) {
                    z.write(e.getValue().getBytes(StandardCharsets.UTF_8));
                }
                z.closeEntry();
            }
        }
        return zip;
    }

    private static Map<String, String> entries(String... nameThenText) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i < nameThenText.length; i += 2) {
            m.put(nameThenText[i], nameThenText[i + 1]);
        }
        return m;
    }

    @Test
    void unpacksFilesAndFoldersIntoTheFolder(@TempDir Path tmp) throws IOException {
        Path zip = zip(
                tmp.resolve("a.zip"),
                entries("reports/", "", "reports/junit.xml", "<testsuite/>", "build/app.jar", "jar", "top.txt", "t"));
        Path into = tmp.resolve("out/test");
        assertEquals(3, ArtifactZip.extract(zip, into));
        assertEquals("<testsuite/>", Files.readString(into.resolve("reports/junit.xml")));
        assertEquals("jar", Files.readString(into.resolve("build/app.jar")));
        assertEquals("t", Files.readString(into.resolve("top.txt")));
    }

    @Test
    void aSecondDownloadReplacesTheFirstsFiles(@TempDir Path tmp) throws IOException {
        Path into = tmp.resolve("out");
        ArtifactZip.extract(zip(tmp.resolve("1.zip"), entries("a.txt", "one")), into);
        ArtifactZip.extract(zip(tmp.resolve("2.zip"), entries("a.txt", "two")), into);
        assertEquals("two", Files.readString(into.resolve("a.txt")));
    }

    @Test
    void anEntryThatClimbsOutRefusesTheWholeArchive(@TempDir Path tmp) throws IOException {
        for (String evil : new String[] {"../evil.txt", "a/../../evil.txt", "..\\evil.txt", "a\\..\\..\\evil.txt"}) {
            Path zip = zip(tmp.resolve("slip.zip"), entries("first.txt", "fine", evil, "pwned"));
            Path into = tmp.resolve("out");
            IOException e = assertThrows(IOException.class, () -> ArtifactZip.extract(zip, into), evil);
            assertTrue(e.getMessage().contains("outside the folder"), e.getMessage());
            assertFalse(Files.exists(tmp.resolve("evil.txt")), evil);
            assertFalse(Files.exists(into.resolve("first.txt")), "nothing is written for a refused archive: " + evil);
        }
    }

    @Test
    void anAbsoluteEntryIsRefused(@TempDir Path tmp) throws IOException {
        for (String evil : new String[] {"/etc/evil", "\\evil", "C:/evil", "c:\\evil"}) {
            Path zip = zip(tmp.resolve("abs.zip"), entries(evil, "x"));
            IOException e = assertThrows(IOException.class, () -> ArtifactZip.extract(zip, tmp.resolve("out")), evil);
            assertTrue(e.getMessage().contains("absolute"), e.getMessage());
        }
    }

    @Test
    void anEntryNamedAsTheFolderItselfIsRefused(@TempDir Path tmp) {
        assertThrows(IOException.class, () -> ArtifactZip.target(tmp, "a/.."));
        assertThrows(IOException.class, () -> ArtifactZip.target(tmp, ""));
    }

    @Test
    void writingThroughASymbolicLinkIsRefused(@TempDir Path tmp) throws IOException {
        Path elsewhere = Files.createDirectories(tmp.resolve("elsewhere"));
        Path into = Files.createDirectories(tmp.resolve("out"));
        try {
            Files.createSymbolicLink(into.resolve("link"), elsewhere);
        } catch (UnsupportedOperationException | IOException noLinks) {
            assumeTrue(false, "this file system makes no symbolic links");
        }
        Path zip = zip(tmp.resolve("link.zip"), entries("link/x.txt", "pwned"));
        IOException e = assertThrows(IOException.class, () -> ArtifactZip.extract(zip, into));
        assertTrue(e.getMessage().contains("symbolic link"), e.getMessage());
        assertFalse(Files.exists(elsewhere.resolve("x.txt")));
    }

    @Test
    void aFileThatIsNoZipIsSaidToBeNone(@TempDir Path tmp) throws IOException {
        Path html = Files.writeString(tmp.resolve("a.zip"), "<html>sign in</html>");
        IOException e = assertThrows(IOException.class, () -> ArtifactZip.extract(html, tmp.resolve("out")));
        assertTrue(e.getMessage().contains("not a zip"), e.getMessage());
        assertFalse(Files.exists(tmp.resolve("out")), "nothing made for a download that is no archive");
    }
}
