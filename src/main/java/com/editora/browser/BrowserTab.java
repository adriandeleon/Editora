package com.editora.browser;

import java.time.Duration;

/**
 * One tab (a target) of a {@link BrowserEngine}: the page one chat sees. Blocking, so never on the FX thread.
 *
 * <p>Coming with later milestones (docs/ade-browser.md): back, forward, reload, live frames and input (B2); the page
 * as text, clicks, typing and screenshots (B3); console and network events (B4).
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
}
