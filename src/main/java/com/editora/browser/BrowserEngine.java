package com.editora.browser;

import java.util.List;
import java.util.OptionalLong;

/**
 * One browser process the ADE drives, behind a protocol: the Chrome DevTools protocol today ({@link CdpEngine}),
 * WebDriver BiDi for Firefox later (docs/ade-browser.md, milestone B6). Every method may block on the browser, so none
 * runs on the FX thread.
 *
 * <p>B1 has what starting the browser and one tab per chat need. What the Preview pane and the agent's tools add later
 * hangs off {@link BrowserTab}: live frames and input (B2), the page's text, clicks and screenshots (B3), console and
 * network events (B4).
 */
public interface BrowserEngine extends AutoCloseable {

    /**
     * Starts the browser if it is not running: after a crash or {@link #close()}, a new process. Returns once it
     * answers. Throws with {@link BrowserException.Reason#NOT_FOUND}, {@code BLOCKED_BY_POLICY}, {@code NO_PORT_FILE}
     * or {@code EXITED} when it cannot.
     */
    void start() throws BrowserException;

    /** Whether the browser process is up and connected. */
    boolean running();

    /** The browser's own process id while it runs: the root of the tree {@link #close()} ends. */
    OptionalLong pid();

    /** A new tab on {@code about:blank}. */
    BrowserTab openTab() throws BrowserException;

    /** The tabs open now, as the browser lists them (the engine's own and any a page opened). */
    List<BrowserTab> tabs() throws BrowserException;

    /**
     * Called once when a running browser exits without {@link #close()}: a crash, a kill, a lost connection. On some
     * thread of the engine's; the next {@link #start()} starts it again. The listener is told which run ended, as
     * {@link #run()} numbered it: an exit can be heard after a new run started (it waits for a lock the start holds),
     * and is then not the running browser's.
     */
    void onExit(ExitListener listener);

    /** The number of the browser's run now, or of its last one: each new process {@link #start()} makes counts one. */
    long run();

    /** Hears the exits {@link #onExit} reports. */
    @FunctionalInterface
    interface ExitListener {
        /** Run {@code run} ended without {@link #close()}, for {@code why}. */
        void exited(long run, BrowserException why);
    }

    /** Ends the browser's process tree. Never throws; a no-op when it is not running. */
    @Override
    void close();
}
