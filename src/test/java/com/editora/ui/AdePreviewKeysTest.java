package com.editora.ui;

import javafx.scene.input.KeyCode;

import com.editora.browser.BrowserTab;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What a key typed into the Preview pane is to the browser (docs/ade-browser.md, "The Preview pane"), and which
 * chords still reach the window, and which addresses the address row opens.
 */
class AdePreviewKeysTest {

    private static final int NONE = 0;

    @Test
    void aKeyThatTypesNothingGoesRawWithItsDomNameAndCode() {
        BrowserTab.KeyEvent left = AdePreviewKeys.raw(KeyCode.LEFT, true, NONE);
        assertEquals(new BrowserTab.KeyEvent(true, "ArrowLeft", "ArrowLeft", 37, "", NONE), left);
        assertEquals(
                new BrowserTab.KeyEvent(false, "Backspace", "Backspace", 8, "", NONE),
                AdePreviewKeys.raw(KeyCode.BACK_SPACE, false, NONE));
        assertEquals("F12", AdePreviewKeys.raw(KeyCode.F12, true, NONE).key());
        assertEquals(123, AdePreviewKeys.raw(KeyCode.F12, true, NONE).keyCode());
        assertEquals(
                "Tab", AdePreviewKeys.raw(KeyCode.TAB, true, BrowserTab.SHIFT).key());
        assertEquals(
                BrowserTab.SHIFT,
                AdePreviewKeys.raw(KeyCode.TAB, true, BrowserTab.SHIFT).modifiers());
    }

    @Test
    void enterTypesACarriageReturnAsABrowsersOwnEnterDoes() {
        assertEquals("\r", AdePreviewKeys.raw(KeyCode.ENTER, true, NONE).text(), "a form submits");
        assertEquals(
                "\r", AdePreviewKeys.raw(KeyCode.ENTER, true, BrowserTab.SHIFT).text(), "a text area breaks");
        assertEquals(
                "", AdePreviewKeys.raw(KeyCode.ENTER, true, BrowserTab.CTRL).text(), "Ctrl+Enter is a shortcut");
        assertEquals("", AdePreviewKeys.raw(KeyCode.ENTER, false, NONE).text(), "a key up types nothing");
    }

    @Test
    void aShortcutGoesRawAndAPrintableKeyWaitsForItsCharacter() {
        assertEquals(
                new BrowserTab.KeyEvent(true, "a", "KeyA", 65, "", BrowserTab.CTRL),
                AdePreviewKeys.raw(KeyCode.A, true, BrowserTab.CTRL));
        assertEquals(
                "Z",
                AdePreviewKeys.raw(KeyCode.Z, true, BrowserTab.META | BrowserTab.SHIFT)
                        .key());
        assertEquals(
                new BrowserTab.KeyEvent(true, "5", "Digit5", 53, "", BrowserTab.ALT),
                AdePreviewKeys.raw(KeyCode.DIGIT5, true, BrowserTab.ALT));
        assertNull(AdePreviewKeys.raw(KeyCode.A, true, NONE), "typed as its character");
        assertNull(AdePreviewKeys.raw(KeyCode.A, true, BrowserTab.SHIFT), "Shift+A is a character too");
        assertNull(AdePreviewKeys.raw(KeyCode.SHIFT, true, NONE), "a modifier alone is in the bits");
        assertNull(AdePreviewKeys.raw(KeyCode.NUMPAD5, true, BrowserTab.CTRL), "no shortcut on the keypad");
        assertNull(AdePreviewKeys.plain(KeyCode.COMMA, false));
    }

    @Test
    void aCharacterIsTypedWithItsKeyAndTextAndThenLetGo() {
        BrowserTab.KeyEvent a = AdePreviewKeys.typed("a", NONE);
        assertEquals(new BrowserTab.KeyEvent(true, "a", "KeyA", 65, "a", NONE), a);
        assertEquals(new BrowserTab.KeyEvent(false, "a", "KeyA", 65, "", NONE), AdePreviewKeys.up(a));
        assertEquals("Digit7", AdePreviewKeys.typed("7", NONE).code());
        assertEquals("Space", AdePreviewKeys.typed(" ", NONE).code());
        assertEquals(
                BrowserTab.SHIFT,
                AdePreviewKeys.typed("A", BrowserTab.SHIFT | BrowserTab.ALT).modifiers());
        BrowserTab.KeyEvent e = AdePreviewKeys.typed("é", NONE);
        assertEquals("é", e.text());
        assertEquals("", e.code(), "a character no key names is only its text");
        assertEquals("😀", AdePreviewKeys.typed("😀", NONE).text());
        assertNull(AdePreviewKeys.typed("\r", NONE), "a control character came as a raw key");
        assertNull(AdePreviewKeys.typed("\u007f", NONE));
        assertNull(AdePreviewKeys.typed("", NONE));
    }

    @Test
    void theModifierBitsAreCdps() {
        assertEquals(1, AdePreviewKeys.modifiers(true, false, false, false));
        assertEquals(2, AdePreviewKeys.modifiers(false, true, false, false));
        assertEquals(4, AdePreviewKeys.modifiers(false, false, true, false));
        assertEquals(8, AdePreviewKeys.modifiers(false, false, false, true));
        assertEquals(15, AdePreviewKeys.modifiers(true, true, true, true));
    }

    @Test
    void theAdesOwnCommandsReachTheWindowAndEveryOtherKeyIsThePages() {
        assertTrue(AdePreviewPane.reachesWindow("C-M-9", "tool.adePreview"));
        assertTrue(AdePreviewPane.reachesWindow("C-M-w", "ade.nextWaiting"));
        assertTrue(AdePreviewPane.reachesWindow("C-S-p", "palette.show"));
        assertTrue(AdePreviewPane.reachesWindow("M-pagedown", "window.other"));
        assertTrue(AdePreviewPane.reachesWindow("C-M-y", "agent.permission.allow"));
        assertFalse(AdePreviewPane.reachesWindow("C-a", "nav.lineStart"), "Ctrl+A is the page's");
        assertFalse(AdePreviewPane.reachesWindow("C-f", "find.show"), "the page's own find");
        assertFalse(AdePreviewPane.reachesWindow("tab", null));
    }

    @Test
    void theAddressRowOpensWhatWasMeant() {
        assertEquals("http://localhost:5173", AdePreviewPane.normalize("5173"));
        assertEquals("http://localhost:3000/app", AdePreviewPane.normalize(":3000/app"));
        assertEquals("http://localhost:8080/x", AdePreviewPane.normalize("localhost:8080/x"));
        assertEquals("http://localhost", AdePreviewPane.normalize("localhost"));
        assertEquals("http://app.localhost/", AdePreviewPane.normalize("app.localhost/"));
        assertEquals("http://127.0.0.1:9000", AdePreviewPane.normalize(" 127.0.0.1:9000 "));
        assertEquals("http://[::1]:8000", AdePreviewPane.normalize("[::1]:8000"));
        assertEquals("http://devbox:8080", AdePreviewPane.normalize("devbox:8080"), "a port means a dev server");
        assertEquals("https://example.com/a?b=1", AdePreviewPane.normalize("example.com/a?b=1"));
        assertEquals("https://example.com", AdePreviewPane.normalize("https://example.com"));
        assertEquals("http://example.com", AdePreviewPane.normalize("HTTP://example.com"));
        assertEquals("file:///tmp/index.html", AdePreviewPane.normalize("file:///tmp/index.html"));
        assertEquals("about:blank", AdePreviewPane.normalize("about:blank"));
        assertNull(AdePreviewPane.normalize(""));
        assertNull(AdePreviewPane.normalize("two words"));
        assertNull(AdePreviewPane.normalize("chrome://settings"), "browser-internal pages never open");
        assertNull(AdePreviewPane.normalize("javascript:alert(1)"));
        assertNull(AdePreviewPane.normalize("view-source:http://x"));
        assertNull(AdePreviewPane.normalize("ftp://example.com"));
        assertNull(AdePreviewPane.normalize("http://"));
    }
}
