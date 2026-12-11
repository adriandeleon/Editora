package com.editora.browser;

import java.time.Duration;
import java.util.function.Consumer;

/**
 * One tab (a target) of a {@link BrowserEngine}: the page one chat sees. Blocking, so never on the FX thread.
 *
 * <p>B1 opens pages and reads their title and URL. B2 adds what the Preview pane needs: back, forward and reload, the
 * page's frames as a screencast, and the user's mouse, wheel, keys and IME text. Coming with later milestones
 * (docs/ade-browser.md): the page as text, clicks on elements and screenshots (B3); console and network events (B4).
 */
public interface BrowserTab {

    /** The browser's id of the tab, stable while it is open. */
    String id();

    /**
     * Opens {@code url} and returns once the page has loaded ({@code load} fired) or {@code timeout} ran out. Throws
     * {@link BrowserException.Reason#PAGE_FAILED} with the browser's error when it could not load it, {@code TIMEOUT}
     * when it did not finish in time, {@code EXITED} when the browser went.
     */
    void navigate(String url, Duration timeout) throws BrowserException;

    /** The page's title now. */
    String title() throws BrowserException;

    /** The page's URL now. */
    String url() throws BrowserException;

    /** Whether the tab was closed: by {@link #close()}, by the page, or with the browser. */
    boolean closed();

    /** Closes the tab. Never throws; a no-op when it is already closed. */
    void close();

    // --- B2: what the Preview pane drives -------------------------------------------------------------------------

    /**
     * Goes one page back ({@code delta} -1) or forward (+1) in the tab's history; false when there is no such page.
     */
    boolean go(int delta) throws BrowserException;

    /** Loads the page again, without waiting for it. */
    void reload() throws BrowserException;

    /**
     * Lays the page out at {@code width} × {@code height} CSS pixels, as a phone or tablet when {@code mobile}; 0 × 0
     * puts back the browser's own size.
     */
    void viewport(int width, int height, boolean mobile) throws BrowserException;

    /**
     * Sends the page's frames to {@code frames} while it changes, each a JPEG at most {@code maxWidth} × {@code
     * maxHeight} pixels. The browser sends the next frame only once the last was acknowledged ({@link #frameShown}),
     * so a slow viewer slows the browser rather than piling frames up. {@code frames} is called on the connection's
     * thread: it hands the frame on and returns. A second call replaces the first's viewer and size.
     */
    void screencast(int maxWidth, int maxHeight, Consumer<Frame> frames) throws BrowserException;

    /** Stops the frames, if any were asked for. Never throws. */
    void stopScreencast();

    /**
     * Frame {@code ack} ({@link Frame#ack}) was shown, or let go: the browser may send the next. Returns at once, from
     * any thread; nothing for a frame already acknowledged, as a stop or a new screencast acknowledges every frame
     * handed out first (the browser ignores an acknowledgement that comes after them).
     */
    void frameShown(int ack);

    /** A press, release or move of the mouse at {@code x}, {@code y} (CSS pixels of the page). */
    void mouse(MouseEvent event) throws BrowserException;

    /** A wheel turn at {@code x}, {@code y}: {@code dx}, {@code dy} CSS pixels, down and right positive. */
    void wheel(double x, double y, double dx, double dy, int modifiers) throws BrowserException;

    /** A key going down or up ({@link KeyEvent}). */
    void key(KeyEvent event) throws BrowserException;

    /** Text typed or committed by an input method, inserted where the page's caret is. */
    void insertText(String text) throws BrowserException;

    /**
     * The text an input method is composing, not yet committed, shown at the caret with {@code selectionStart} to
     * {@code selectionEnd} selected. An empty text ends the composition.
     */
    void compose(String text, int selectionStart, int selectionEnd) throws BrowserException;

    /** The text selected in the page now, or "" (for Copy). */
    String selection() throws BrowserException;

    /**
     * Calls {@code listener} with the page's URL each time the tab's main frame moves to another (a load, a link, a
     * history change in the page). Called on the connection's thread. Returns what stops it.
     */
    Runnable onNavigated(Consumer<String> listener) throws BrowserException;

    /** A screencast frame: the JPEG, the number to acknowledge it with, and the page area it shows in CSS pixels. */
    record Frame(byte[] jpeg, int ack, double pageWidth, double pageHeight) {}

    /** Modifier bits, as CDP counts them. */
    int ALT = 1;

    int CTRL = 2;
    int META = 4;
    int SHIFT = 8;

    /** What the mouse did. */
    enum MouseAction {
        PRESSED("mousePressed"),
        RELEASED("mouseReleased"),
        MOVED("mouseMoved");

        final String cdp;

        MouseAction(String cdp) {
            this.cdp = cdp;
        }
    }

    /** A mouse button. */
    enum Button {
        NONE("none", 0),
        LEFT("left", 1),
        RIGHT("right", 2),
        MIDDLE("middle", 4);

        final String cdp;

        /** Its bit in {@link MouseEvent#buttons}. */
        public final int bit;

        Button(String cdp, int bit) {
            this.cdp = cdp;
            this.bit = bit;
        }
    }

    /**
     * A mouse event: what happened, where (CSS pixels of the page), which button changed, the buttons held down after
     * it ({@link Button#bit}s), the click count of a press or release, and the modifiers.
     */
    record MouseEvent(MouseAction action, double x, double y, Button button, int buttons, int clicks, int modifiers) {}

    /**
     * A key going down ({@code down}) or up: its DOM {@code key} ({@code "a"}, {@code "Enter"}), its {@code code}
     * ({@code "KeyA"}), its Windows virtual key code, the text it types ("" for none), and the modifiers. A key down
     * with text types it; one without is a raw key down (arrows, Backspace, shortcuts).
     */
    record KeyEvent(boolean down, String key, String code, int keyCode, String text, int modifiers) {}
}
