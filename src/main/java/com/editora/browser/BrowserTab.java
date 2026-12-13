package com.editora.browser;

import java.time.Duration;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;

/**
 * One tab (a target) of a {@link BrowserEngine}: the page one chat sees. Blocking, so never on the FX thread.
 *
 * <p>B1 opens pages and reads their title and URL. B2 adds what the Preview pane needs: back, forward and reload, the
 * page's frames as a screencast, and the user's mouse, wheel, keys and IME text. B3 adds what the agent's tools need:
 * the page as elements, an element's place, focus and screenshots, and a guard on where the page may go. B4 adds the
 * page's console and network ({@link #log}), recorded only once something asks for them.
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
     * Tells the page the user prefers {@code scheme} ({@code light} or {@code dark}) as its {@code prefers-color-scheme}
     * media feature; null puts back the system's. The tab keeps it while it lives (the ADE's Preview pane, gap G13).
     */
    void colorScheme(@Nullable String scheme) throws BrowserException;

    /** The scheme {@link #colorScheme(String)} set last, or null for the system's. */
    @Nullable
    String colorScheme();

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

    // --- B3: what the agent's tools need -------------------------------------------------------------------------

    /**
     * The main frame's accessibility tree now, in document order, the nodes the browser marks ignored left out (their
     * children keep the depth of the ignored node's parent).
     */
    List<Element> elements() throws BrowserException;

    /**
     * Scrolls element {@code ref} ({@link Element#ref}) into view and returns its box in CSS pixels of the viewport;
     * null when the page has no such element now, or it has no box (hidden, or not laid out).
     */
    @Nullable
    Rect scrollTo(int ref) throws BrowserException;

    /** Gives element {@code ref} the keyboard focus; false when the page has no such element now. */
    boolean focus(int ref) throws BrowserException;

    /** Whether element {@code ref} is a password field ({@code <input type=password>}). */
    boolean password(int ref) throws BrowserException;

    /**
     * The viewport, or the part {@code clip} of it (CSS pixels of the viewport), as a PNG whose longer side is at most
     * {@code maxSide} pixels. Returns the PNG and its size.
     */
    Picture screenshot(@Nullable Rect clip, int maxSide) throws BrowserException;

    /**
     * From now on the main frame loads only the documents {@code allowed} accepts (by URL), the redirects of a
     * request as well; another is stopped before it is asked for, the page stays where it was, and {@code blocked}
     * hears its URL. A window the page opens is closed as it opens. A second call replaces the first's rule; it holds
     * until the tab closes. {@code blocked} is called on the connection's thread.
     */
    void guard(Predicate<String> allowed, Consumer<String> blocked) throws BrowserException;

    /** Focuses element {@code ref} and selects all its text, for typing over it; false when it is not there now. */
    boolean selectAll(int ref) throws BrowserException;

    /**
     * Starts watching the main frame for a navigation, before an action that may start one (a click, Enter): {@link
     * Watch#settle} then waits for it. Close it after.
     */
    Watch watch() throws BrowserException;

    // --- B4: console and network ---------------------------------------------------------------------------------

    /**
     * The tab's console and network ({@link PageLog}), recorded from the first call on and until the tab closes: the
     * browser's console and network events are turned on then, never before, so a page nobody asks about sends none.
     * Console messages the page logged before are taken from the browser, which keeps those of the page it shows;
     * requests made before are not known. The same log each time.
     */
    PageLog log() throws BrowserException;

    /** The tab's log if something asked for it already ({@link #log}), else null; never turns it on. */
    @Nullable
    PageLog loggedSoFar();

    /** What {@link #watch} returns. */
    interface Watch extends AutoCloseable {

        /**
         * Waits up to {@code start} for the main frame to start a navigation and, when one starts, up to {@code load}
         * for it to load, stop or be stopped by the {@link #guard}; true when one started.
         */
        boolean settle(Duration start, Duration load) throws InterruptedException;

        @Override
        void close();
    }

    /**
     * One node of the page's accessibility tree: {@code ref} names its DOM element for {@link #scrollTo}, {@link
     * #focus} and {@link #password} (0 when it has none), its role ({@code button}, {@code link}, {@code
     * StaticText}), accessible name, value, depth from the root, and states such as {@code focused}, {@code checked},
     * {@code disabled}, {@code level=2}.
     */
    record Element(int ref, String role, String name, String value, int depth, List<String> states) {}

    /** A box in CSS pixels. */
    record Rect(double x, double y, double width, double height) {

        /** Its centre. */
        public double centerX() {
            return x + width / 2;
        }

        public double centerY() {
            return y + height / 2;
        }
    }

    /** A PNG and its size in pixels. */
    record Picture(byte[] png, int width, int height) {}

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
