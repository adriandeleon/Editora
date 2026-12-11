package com.editora.browser;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * A browser started with its DevTools pipe ({@link PosixPipeLaunch}, {@link WindowsPipeLaunch}): the process, whose
 * output is its stdout and stderr merged, and Editora's ends of the pipe, to the browser's fd 3 and from its fd 4.
 */
record PipedProcess(Process process, OutputStream toBrowser, InputStream fromBrowser) {

    /** Closes Editora's ends: the browser reads the end of its input and ends. */
    void closeEnds() {
        try {
            toBrowser.close();
        } catch (IOException ignored) {
            // already gone
        }
        try {
            fromBrowser.close();
        } catch (IOException ignored) {
            // already gone
        }
    }
}
