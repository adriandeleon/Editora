package com.editora.tray;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The tray icon's pictures (docs/ade-tray.md): the app icon at a tray's size, with a dot or the waiting count. */
class TrayImagesTest {

    @Test
    void theBadgeSaysTheCountUpToNine() {
        assertEquals("", TrayImages.badge(0));
        assertEquals("1", TrayImages.badge(1));
        assertEquals("9", TrayImages.badge(9));
        assertEquals("9+", TrayImages.badge(10));
    }

    @Test
    void aSizeIsScaledFromTheNextLargerIcon() {
        assertEquals(16, TrayImages.source(16));
        assertEquals(32, TrayImages.source(22));
        assertEquals(48, TrayImages.source(36));
        assertEquals(256, TrayImages.source(512));
    }

    @Test
    void theIdleIconIsTheAppIconAndTheOthersMarkItsCorner() {
        for (int size : new int[] {16, 22, 24, 32, 48}) {
            int[] idle = TrayImages.argb(TrayView.State.IDLE, 0, size);
            int[] working = TrayImages.argb(TrayView.State.WORKING, 0, size);
            int[] waiting = TrayImages.argb(TrayView.State.WAITING, 3, size);
            assertEquals(size * size, idle.length);
            assertEquals(0, differ(idle, working, size, 0), "the dot is in the corner only, at " + size);
            assertEquals(0, differ(idle, waiting, size, 0), "the badge is in the corner only, at " + size);
            assertTrue(differ(idle, working, size, 1) > size, "a dot while an agent works, at " + size);
            assertTrue(differ(idle, waiting, size, 1) > size, "a badge while a session waits, at " + size);
            assertTrue(differ(working, waiting, size, 1) > size, "amber is not blue, at " + size);
        }
    }

    /**
     * How many pixels differ in the top-left third ({@code corner} 0, which a badge never reaches) or the bottom-right
     * half (1, where the dot and the badge are).
     */
    private static int differ(int[] a, int[] b, int size, int corner) {
        int from = corner == 0 ? 0 : size / 2;
        int to = corner == 0 ? size / 3 : size;
        int n = 0;
        for (int y = from; y < to; y++) {
            for (int x = from; x < to; x++) {
                if (a[y * size + x] != b[y * size + x]) {
                    n++;
                }
            }
        }
        return n;
    }

    @Test
    void theCountIsWrittenOnlyWhereItCanBeRead() {
        // At 16 px the badge is a plain amber dot whatever the count; at 32 px the digits differ.
        assertArrayEquals(
                TrayImages.argb(TrayView.State.WAITING, 1, 16), TrayImages.argb(TrayView.State.WAITING, 7, 16));
        assertNotEquals(
                java.util.Arrays.hashCode(TrayImages.argb(TrayView.State.WAITING, 1, 32)),
                java.util.Arrays.hashCode(TrayImages.argb(TrayView.State.WAITING, 7, 32)));
    }

    @Test
    void aTemplatePixelIsBlackAsOpaqueAsTheIconIsDark() {
        assertEquals(0xFF000000, TrayImages.templatePixel(0xFF1B1D27), "the dark square stays");
        assertEquals(0x00000000, TrayImages.templatePixel(0xFF2DD4BF), "the light glyph is a hole");
        assertEquals(0x00000000, TrayImages.templatePixel(0x00000000), "clear stays clear");
        int[] template = TrayImages.template(TrayView.State.IDLE, 36);
        for (int p : template) {
            assertEquals(0, p & 0x00FFFFFF, "a template is black only");
        }
    }

    @Test
    void aWorkingTemplateHasItsDotCutIn() {
        int size = 36;
        int[] idle = TrayImages.template(TrayView.State.IDLE, size);
        int[] working = TrayImages.template(TrayView.State.WORKING, size);
        assertNotEquals(java.util.Arrays.hashCode(idle), java.util.Arrays.hashCode(working));
        assertEquals(idle[3 * size + 3], working[3 * size + 3]);
    }

    @Test
    void thePngIsThePicture() throws Exception {
        int[] argb = TrayImages.argb(TrayView.State.WAITING, 2, 36);
        BufferedImage read = ImageIO.read(new ByteArrayInputStream(TrayImages.png(argb, 36)));
        assertEquals(36, read.getWidth());
        assertArrayEquals(argb, read.getRGB(0, 0, 36, 36, null, 0, 36));
        assertTrue(argb.length > 0);
    }
}
