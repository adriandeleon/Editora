package com.editora.lsp;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A typescript-language-server whose tsserver runs out of memory, as on VS Code's repository with Node's 4 GB heap.
 * Run as a child JVM by tests: {@code <mode> <log file>}. Every launch appends "start" to the log, and the
 * {@code initialize} request's body after it. Once initialized it says what the real one says:
 *
 * <ul>
 *   <li>{@code log}: {@code [tsserver] Exited. Code: null. Signal: SIGABRT} as an error {@code window/logMessage},
 *       and then stays up answering every request with null (typescript-language-server 5.3 outlives its tsserver);
 *   <li>{@code stderr}: V8's "Reached heap limit … JavaScript heap out of memory" on its own stderr, and exits 134
 *       (the server's own Node.js ran out).
 * </ul>
 */
public final class OutOfMemoryLanguageServerMain {

    static final String ABORT = "[lspserver] [tsclient] [tsserver] Exited. Code: null. Signal: SIGABRT";

    static final String V8_FATAL = "FATAL ERROR: Reached heap limit Allocation failed - JavaScript heap out of memory";

    private OutOfMemoryLanguageServerMain() {}

    public static void main(String[] args) throws Exception {
        String mode = args[0];
        Path log = Path.of(args[1]);
        append(log, "start");
        InputStream in = System.in;
        OutputStream out = System.out;
        while (true) {
            String body = read(in);
            if (body == null) {
                return;
            }
            Matcher method = Pattern.compile("\"method\"\\s*:\\s*\"([^\"]+)\"").matcher(body);
            Matcher id = Pattern.compile("\"id\"\\s*:\\s*(\"[^\"]*\"|\\d+)").matcher(body);
            String name = method.find() ? method.group(1) : "";
            boolean request = id.find();
            if ("initialize".equals(name)) {
                append(log, body);
                write(out, "{\"jsonrpc\":\"2.0\",\"id\":" + id.group(1) + ",\"result\":{\"capabilities\":{}}}");
            } else if ("initialized".equals(name)) {
                if ("stderr".equals(mode)) {
                    System.err.println("<--- Last few GCs --->");
                    System.err.println(V8_FATAL);
                    System.err.flush();
                    System.exit(134);
                }
                write(
                        out,
                        "{\"jsonrpc\":\"2.0\",\"method\":\"window/logMessage\",\"params\":{\"type\":1,\"message\":\""
                                + ABORT + "\"}}");
            } else if ("exit".equals(name)) {
                return;
            } else if (request) {
                write(out, "{\"jsonrpc\":\"2.0\",\"id\":" + id.group(1) + ",\"result\":null}");
            }
        }
    }

    private static void append(Path log, String line) throws IOException {
        Files.writeString(
                log, line + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    private static String read(InputStream in) throws IOException {
        ByteArrayOutputStream header = new ByteArrayOutputStream();
        while (!header.toString(StandardCharsets.US_ASCII).endsWith("\r\n\r\n")) {
            int b = in.read();
            if (b < 0) {
                return null;
            }
            header.write(b);
        }
        Matcher m = Pattern.compile("Content-Length: (\\d+)").matcher(header.toString(StandardCharsets.US_ASCII));
        int length = m.find() ? Integer.parseInt(m.group(1)) : 0;
        return new String(in.readNBytes(length), StandardCharsets.UTF_8);
    }

    private static synchronized void write(OutputStream out, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        out.write(("Content-Length: " + bytes.length + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        out.write(bytes);
        out.flush();
    }
}
