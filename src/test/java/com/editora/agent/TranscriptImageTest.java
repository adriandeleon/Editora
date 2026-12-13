package com.editora.agent;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import javax.imageio.ImageIO;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pictures in a transcript (docs/ade-transcript.md, "Images"; ADE vs Claude Code Desktop gap G5): what a picture
 * holds and where its bytes are, their dimensions read from the header, and an ACP tool call's image content parsed
 * into its pictures.
 */
class TranscriptImageTest {

    @TempDir
    Path dir;

    private static final ObjectMapper M = new ObjectMapper();

    /** A picture of {@code w} × {@code h} in {@code format} (png, jpg, gif, bmp), as its bytes. */
    static byte[] picture(int w, int h, String format) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                img.setRGB(x, y, (x * 7 + y * 13) & 0xFFFFFF);
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, format, out);
        return out.toByteArray();
    }

    @Test
    void theHeaderGivesTheSizeOfEachKnownTypeWithoutDecoding() throws Exception {
        assertArrayEquals(new int[] {40, 30}, ImageHeader.size(picture(40, 30, "png")));
        assertArrayEquals(new int[] {41, 29}, ImageHeader.size(picture(41, 29, "jpg")));
        assertArrayEquals(new int[] {12, 9}, ImageHeader.size(picture(12, 9, "gif")));
        assertArrayEquals(new int[] {7, 5}, ImageHeader.size(picture(7, 5, "bmp")));
        // WebP, by hand: a lossless (VP8L) header for 300 × 200
        byte[] webp = new byte[30];
        System.arraycopy("RIFF".getBytes(), 0, webp, 0, 4);
        System.arraycopy("WEBPVP8L".getBytes(), 0, webp, 8, 8);
        int bits = (300 - 1) | (200 - 1) << 14;
        webp[21] = (byte) bits;
        webp[22] = (byte) (bits >> 8);
        webp[23] = (byte) (bits >> 16);
        webp[24] = (byte) (bits >> 24);
        assertArrayEquals(new int[] {300, 200}, ImageHeader.size(webp));
        assertArrayEquals(new int[] {0, 0}, ImageHeader.size("not a picture".getBytes()));
        assertArrayEquals(new int[] {0, 0}, ImageHeader.size(new byte[] {(byte) 0x89, 'P', 'N', 'G'}));
    }

    private static byte[] bytes(int... values) {
        byte[] b = new byte[values.length];
        for (int i = 0; i < values.length; i++) {
            b[i] = (byte) values[i];
        }
        return b;
    }

    private static byte[] webp(String chunk, int length) {
        byte[] b = new byte[length];
        System.arraycopy("RIFF".getBytes(), 0, b, 0, 4);
        System.arraycopy(("WEBP" + chunk).getBytes(), 0, b, 8, 8);
        return b;
    }

    @Test
    void aJpegsSizeIsFoundPastItsOtherSegmentsAndAnOddHeaderIsNotKnown() throws Exception {
        byte[] jpeg = bytes(
                0xFF, 0xD8, // start
                0x00, // a stray byte between segments
                0xFF, 0xFF, // fill
                0xFF, 0xD0, // a restart marker: no length
                0xFF, 0xE0, 0x00, 0x04, 0x4A, 0x46, // APP0, length 4
                0xFF, 0xC4, 0x00, 0x02, // DHT is not a frame
                0xFF, 0xC2, 0x00, 0x11, 0x08, 0x01, 0x2C, 0x02, 0x58, 0x03, 0x00); // SOF2: 600 × 300
        assertArrayEquals(new int[] {600, 300}, ImageHeader.size(jpeg));
        byte[] shortSegment = bytes(0xFF, 0xD8, 0xFF, 0xE0, 0x00, 0x01, 0, 0, 0, 0, 0, 0, 0, 0);
        assertArrayEquals(new int[] {0, 0}, ImageHeader.size(shortSegment), "a segment shorter than its length");
        assertArrayEquals(new int[] {0, 0}, ImageHeader.size(bytes(0xFF, 0xD8, 0xFF, 0xC0)), "cut short");

        byte[] extended = webp("VP8X", 30);
        extended[24] = (byte) (1920 - 1);
        extended[25] = (byte) ((1920 - 1) >> 8);
        extended[27] = (byte) (1080 - 1);
        extended[28] = (byte) ((1080 - 1) >> 8);
        assertArrayEquals(new int[] {1920, 1080}, ImageHeader.size(extended));
        byte[] lossy = webp("VP8 ", 30);
        lossy[26] = (byte) 64;
        lossy[28] = (byte) 48;
        assertArrayEquals(new int[] {64, 48}, ImageHeader.size(lossy));
        assertArrayEquals(new int[] {0, 0}, ImageHeader.size(webp("VP8?", 30)), "a chunk not known");
        byte[] huge = picture(3, 2, "png");
        huge[16] = 0x7F; // width over a million: not believed
        assertArrayEquals(new int[] {0, 0}, ImageHeader.size(huge));
    }

    @Test
    void aPictureFromAnAgentKnowsItsHashSizeAndDimensionsAndIsLetGoOnceStored() throws Exception {
        byte[] png = picture(64, 48, "png");
        TranscriptImage image =
                TranscriptImage.ofBase64("", "image/png", Base64.getEncoder().encodeToString(png));
        assertNotNull(image);
        assertEquals(TranscriptImage.sha256(png), image.knownHash());
        assertEquals(png.length, image.size());
        assertEquals(64, image.width());
        assertEquals(48, image.height());
        assertTrue(image.inMemory());
        assertTrue(TranscriptImage.heldBytes() >= png.length);
        assertArrayEquals(png, image.read());
        assertEquals(image.knownHash() + ".png", image.fileName());

        Path kept = dir.resolve(image.fileName());
        Files.write(kept, png);
        long before = TranscriptImage.heldBytes();
        image.storedAt(kept);
        assertFalse(image.inMemory(), "a log keeps it: let go from memory");
        assertEquals(before - png.length, TranscriptImage.heldBytes());
        assertArrayEquals(png, image.read(), "read from the log's copy");
        Files.delete(kept);
        assertNull(image.read(), "its copy gone (past the cap): not kept");
        assertFalse(image.kept());
    }

    @Test
    void badOrHugeDataIsNotAPicture() {
        assertNull(TranscriptImage.ofBase64("", "image/png", "!!not base64!!"));
        assertNull(TranscriptImage.ofBase64("", "image/png", ""));
        String huge = "A".repeat(TranscriptImage.MAX_BYTES / 3 * 4 + 400);
        TranscriptImage big = TranscriptImage.ofBase64("big.png", "image/png", huge);
        assertNotNull(big);
        assertFalse(big.kept(), "past the size cap: shown as not kept, never decoded");
        assertNull(big.read());
    }

    @Test
    void theUsersFileIsReadOnlyWhenAskedAndItsTypesAreNormal() throws Exception {
        byte[] jpg = picture(20, 10, "jpg");
        Path f = dir.resolve("shot.jpeg");
        Files.write(f, jpg);
        TranscriptImage image = TranscriptImage.ofFile(f, "shot.jpeg", "image/JPG");
        assertEquals("image/jpeg", image.mimeType());
        assertEquals("jpg", image.extension());
        assertNull(image.knownHash(), "nothing read when made");
        assertEquals(-1, image.size());
        assertEquals(TranscriptImage.sha256(jpg), image.hash());
        assertEquals(20, image.width());
        assertEquals(jpg.length, image.size());
        assertFalse(image.inMemory(), "a file's picture is never held");
        assertEquals(TranscriptImage.ofFile(f, "shot.jpeg", "image/jpeg"), image);
        assertNotEquals(TranscriptImage.ofFile(dir.resolve("other.jpeg"), "shot.jpeg", "image/jpeg"), image);
        Files.delete(f);
        assertNull(image.read());
        assertTrue(image.kept(), "the user's own file gone: not marked, it may come back");
        assertTrue(TranscriptImage.shownType("image/webp"));
        assertFalse(TranscriptImage.shownType("image/svg+xml"));
        assertFalse(TranscriptImage.shownType(null));
    }

    @Test
    void pastTheMemoryBudgetTheOldestPicturesNoLogKeptAreLetGo() throws Exception {
        byte[] one = new byte[(int) (TranscriptImage.MEMORY_BUDGET / 4)];
        java.util.List<TranscriptImage> held = new java.util.ArrayList<>();
        for (int i = 0; i < 6; i++) {
            one[0] = (byte) i; // each its own hash
            held.add(TranscriptImage.ofBytes("p" + i, "image/png", one.clone()));
        }
        assertTrue(TranscriptImage.heldBytes() <= TranscriptImage.MEMORY_BUDGET);
        assertFalse(held.getFirst().kept(), "the oldest were let go");
        assertFalse(held.get(1).kept());
        assertTrue(held.getLast().kept());
        assertTrue(held.getLast().inMemory());
        for (TranscriptImage i : held) {
            i.drop();
        }
    }

    @Test
    void anAcpToolCallsImageContentIsItsPicturesAndTextStaysItsOutput() throws Exception {
        byte[] png = picture(100, 50, "png");
        String data = Base64.getEncoder().encodeToString(png);
        JsonNode params = M.readTree("""
                {"sessionId": "s", "update": {"sessionUpdate": "tool_call_update", "toolCallId": "t1",
                 "status": "completed", "content": [
                   {"type": "content", "content": {"type": "image", "mimeType": "image/png", "data": "%s"}},
                   {"type": "content", "content": {"type": "text", "text": "A screenshot of the page"}},
                   {"type": "content", "content": {"type": "image", "mimeType": "image/svg+xml", "data": "PHN2Zz4="}},
                   {"type": "image", "mimeType": "image/png", "data": "%s",
                    "uri": "file:///tmp/shots/page.png"}]}}
                """.formatted(data, data));
        AcpJson.ToolCall call = AcpJson.parseUpdate(params).toolCall();
        assertNotNull(call);
        assertEquals("A screenshot of the page", call.output());
        assertEquals(2, call.images().size(), "an svg is not shown");
        TranscriptImage first = call.images().getFirst();
        assertEquals(100, first.width());
        assertArrayEquals(png, first.read());
        assertEquals("page.png", call.images().get(1).name(), "named by its uri when it has one");

        AcpJson.ToolCall later = new AcpJson.ToolCall("t1", "Take screenshot", null, null, List.of(), "", null);
        assertEquals(List.of(), later.images());
        for (TranscriptImage i : call.images()) {
            i.drop();
        }
    }
}
