package com.editora.browser;

import com.editora.i18n.Messages;
import org.jspecify.annotations.Nullable;

/**
 * Why the ADE's browser could not do what was asked, as a {@link Reason} the Preview pane's empty states and the
 * agent's tools can say in words ({@link #userMessage()}), and a detail for the log (the program tried, the browser's
 * last output, the protocol's own error).
 */
public final class BrowserException extends Exception {

    /** What went wrong, for the empty state that says so. */
    public enum Reason {
        /** No Chrome, Edge, Chromium, Brave or Vivaldi was found, or the program named in Settings is not there. */
        NOT_FOUND("browser.problem.notFound"),
        /** The browser runs, but an administrator's policy turned its remote debugging off. */
        BLOCKED_BY_POLICY("browser.problem.blockedByPolicy"),
        /** The browser started but never wrote its {@code DevToolsActivePort} file. */
        NO_PORT_FILE("browser.problem.noPortFile"),
        /** The browser exited: at start, or later (a crash, a kill). The next use starts it again. */
        EXITED("browser.problem.exited"),
        /** The browser did not answer in time. */
        TIMEOUT("browser.problem.timeout"),
        /** The page did not load: the browser's own error, such as {@code net::ERR_CONNECTION_REFUSED}. */
        PAGE_FAILED("browser.problem.pageFailed"),
        /** The browser refused a request of the protocol's (its own error message). */
        PROTOCOL("browser.problem.protocol");

        private final String messageKey;

        Reason(String messageKey) {
            this.messageKey = messageKey;
        }

        /** The message-catalog key of the reason's sentence, which takes the detail as {@code {0}}. */
        public String messageKey() {
            return messageKey;
        }
    }

    private final Reason reason;
    private final String detail;

    public BrowserException(Reason reason, String detail) {
        this(reason, detail, null);
    }

    public BrowserException(Reason reason, String detail, @Nullable Throwable cause) {
        super(reason + ": " + detail, cause);
        this.reason = reason;
        this.detail = detail;
    }

    public Reason reason() {
        return reason;
    }

    /** What the log and the agent read beside the reason: a program's path, the browser's output, an error. */
    public String detail() {
        return detail;
    }

    /** The reason in the user's language, with the detail where the sentence has one. */
    public String userMessage() {
        return Messages.tr(reason.messageKey(), detail);
    }
}
