/**
 * The ADE's browser (docs/ade-browser.md): a {@link com.editora.browser.BrowserEngine} that starts the user's own
 * Chromium-family browser headless, on a profile of Editora's, and drives it over the Chrome DevTools protocol; one tab
 * per chat ({@link com.editora.browser.ChatBrowsers}). Nothing here runs until the first use. No dependency on
 * {@code ui}: the window reaches it, never the other way round.
 */
@NullMarked
package com.editora.browser;

import org.jspecify.annotations.NullMarked;
