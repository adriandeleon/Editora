package com.editora.collab;

import java.nio.charset.StandardCharsets;
import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** COLLAB-10: a text's size in a frame is measured without encoding it, the way the codec would encode it. */
class FramesTest {

    @Test
    void lengthsAreWhatTheEncodingTakes() throws Exception {
        ObjectMapper json = new ObjectMapper();
        for (String text : List.of(
                "",
                "plain ascii",
                "quotes \" and \\ back",
                "lines\n\ttabs\r\b\f",
                "control \u0001\u001f",
                "caf\u00e9 \u4e2d\u6587",
                "emoji \ud83d\ude00 pair")) {
            assertEquals(text.getBytes(StandardCharsets.UTF_8).length, Frames.utf8Length(text), text);
            String quoted = json.writeValueAsString(text);
            assertEquals(
                    quoted.getBytes(StandardCharsets.UTF_8).length - 2, Frames.jsonLength(text), "as JSON: " + text);
        }
    }

    @Test
    void aMessageFitsAFrameByItsBytesNotItsCharacters() {
        assertTrue(Frames.fits("short"));
        String ascii = "a".repeat(Frames.MAX_FRAME / 2); // 3 bytes a character would say no
        assertTrue(Frames.fits(ascii));
        assertFalse(Frames.fits("\u4e2d".repeat(Frames.MAX_FRAME / 3 + 1)));
    }
}
