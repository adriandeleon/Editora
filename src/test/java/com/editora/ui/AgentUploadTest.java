package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.editora.agent.AcpJson;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A file the user attaches to a prompt: its text, an image for an agent that reads them, or why it was not sent. */
class AgentUploadTest {

    @TempDir
    Path dir;

    private final List<String> skipped = new ArrayList<>();

    @Test
    void aTextFileFromAnywhereIsSentAsItsText() throws Exception {
        Path notes = Files.writeString(dir.resolve("notes.md"), "# Notes\\nhello\\n");
        AcpJson.Attachment a = AgentCoordinator.upload(notes, false, skipped::add);
        assertNotNull(a);
        assertEquals("notes.md", a.name());
        assertEquals("# Notes\\nhello\\n", a.text());
        assertFalse(a.isImage());
        assertTrue(skipped.isEmpty());
    }

    @Test
    void anImageIsSentToAnAgentThatReadsImagesAndRefusedOtherwise() throws Exception {
        Path shot = Files.write(dir.resolve("shot.PNG"), new byte[] {(byte) 0x89, 'P', 'N', 'G', 0, 1});
        AcpJson.Attachment a = AgentCoordinator.upload(shot, true, skipped::add);
        assertNotNull(a);
        assertTrue(a.isImage());
        assertEquals("image/png", a.mimeType());
        assertEquals(java.util.Base64.getEncoder().encodeToString(Files.readAllBytes(shot)), a.data());

        assertNull(AgentCoordinator.upload(shot, false, skipped::add));
        assertEquals(List.of(tr("agent.upload.noImages", "shot.PNG")), skipped);
    }

    @Test
    void binaryLargeAndMissingFilesAreNotSentAndSaySo() throws Exception {
        Path binary = Files.write(dir.resolve("app.bin"), new byte[] {1, 2, 0, 3});
        Path large = Files.writeString(dir.resolve("big.log"), "x".repeat(AgentCoordinator.MAX_UPLOAD_BYTES + 1));
        assertNull(AgentCoordinator.upload(binary, true, skipped::add));
        assertNull(AgentCoordinator.upload(large, true, skipped::add));
        assertNull(AgentCoordinator.upload(dir.resolve("gone.txt"), true, skipped::add));
        assertEquals(
                List.of(
                        tr("agent.upload.notText", "app.bin"),
                        tr("agent.upload.tooLarge", "big.log"),
                        tr("agent.upload.gone", "gone.txt")),
                skipped);
    }

    @Test
    void imagesAreKnownByExtensionAndChipsSayWhich() {
        assertTrue(AgentMention.isImage(Path.of("/a/b.JPG")));
        assertTrue(AgentMention.isImage(Path.of("x.webp")));
        assertFalse(AgentMention.isImage(Path.of("x.svg")), "an SVG is text");
        assertFalse(AgentMention.isImage(Path.of("Makefile")));
        assertEquals("🖼 b.png", AgentMention.upload(Path.of("/a/b.png")).label());
        assertEquals("📎 c.txt", AgentMention.upload(Path.of("/a/c.txt")).label());
        assertEquals(
                Path.of("/a").toString(),
                AgentMention.upload(Path.of("/a/c.txt")).detail());
        assertEquals("image/jpeg", AgentCoordinator.mimeOf("a.jpeg"));
        assertEquals("image/webp", AgentCoordinator.mimeOf("a.webp"));
        assertTrue(AgentCoordinator.looksBinary(new byte[] {'a', 0}));
        assertFalse(AgentCoordinator.looksBinary("plain".getBytes()));
    }

    /** A dropped picture's type is read from its header, never from a name it does not have. */
    @Test
    void aDroppedPicturesTypeComesFromItsHeader() {
        assertEquals(
                "png", AgentPromptAssist.pictureExtension(new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10}));
        assertEquals("jpg", AgentPromptAssist.pictureExtension(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0}));
        assertEquals(
                "gif",
                AgentPromptAssist.pictureExtension("GIF89a".getBytes(java.nio.charset.StandardCharsets.US_ASCII)));
        assertEquals(
                "webp",
                AgentPromptAssist.pictureExtension(
                        "RIFF\0\0\0\0WEBPVP8 ".getBytes(java.nio.charset.StandardCharsets.US_ASCII)));
        assertEquals(
                null,
                AgentPromptAssist.pictureExtension("<svg>".getBytes(java.nio.charset.StandardCharsets.US_ASCII)),
                "an SVG is not taken: it could load more");
        assertEquals(null, AgentPromptAssist.pictureExtension(new byte[0]));
    }
}
