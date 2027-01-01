package com.editora.dap;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A stand-in for the debugger of a remote program. On its standard streams it quits as {@code gdb -i dap} on a gdbserver does (measured with GDB 16.3): it answers {@code
 * disconnect} at once, and only then ends the remote program; and while that program runs it cannot quit at all.
 * Ending the program is the last step of the script that starts it ({@code RemoteNativeStopFxTest}), after this has
 * exited. Arguments: the program's source, and {@code paused} or {@code running} for what the program does once it has
 * been let run on from the server's hold.
 *
 * <p>With {@code --port N} and the file to write besides, it is CodeLLDB on a gdbserver (measured with 1.12.3): it
 * ends the program first, running or not, which takes it a moment here, and answers {@code disconnect} after that.
 */
final class StandInRemoteDebugger {

    private static final Pattern COMMAND = Pattern.compile("\"command\"\\s*:\\s*\"(\\w+)\"");
    private static final Pattern SEQ = Pattern.compile("\"seq\"\\s*:\\s*(\\d+)");

    private static PrintStream out = new PrintStream(System.out, false, StandardCharsets.UTF_8);
    private static int seq;

    private StandInRemoteDebugger() {}

    public static void main(String[] args) throws Exception {
        String frame = "{\"id\":1,\"name\":\"add\",\"line\":1,\"column\":1,\"source\":{\"path\":\"" + args[0] + "\"}}";
        String held = "{\"id\":1,\"name\":\"_start\",\"line\":0,\"column\":0}";
        boolean stopsAgain = "paused".equals(args[1]);
        boolean running = false;
        boolean entered = false;
        boolean justLetRun = false;
        int attach = 0;
        DataInputStream in = new DataInputStream(System.in);
        Path ended = args.length > 2 ? Path.of(args[2]) : null; // CodeLLDB
        if (ended != null) {
            try (ServerSocket listening =
                    new ServerSocket(Integer.parseInt(args[4]), 1, InetAddress.getLoopbackAddress())) {
                Socket client = listening.accept();
                in = new DataInputStream(client.getInputStream());
                out = new PrintStream(client.getOutputStream(), false, StandardCharsets.UTF_8);
            }
        }
        for (String request = read(in); request != null; request = read(in)) {
            int id = Integer.parseInt(group(SEQ, request));
            String command = group(COMMAND, request);
            switch (command) {
                case "initialize" -> {
                    answer(id, command, "{\"supportsConfigurationDoneRequest\":true}");
                    event("initialized", "{}");
                }
                case "attach", "launch" -> attach = id; // answered once configured
                case "configurationDone" -> {
                    answer(id, command, "{}");
                    answer(attach, ended == null ? "attach" : "launch", "{}");
                    stopped(ended == null ? "attach" : "exception");
                }
                case "stackTrace" -> {
                    if (running && !justLetRun) {
                        send("\"type\":\"response\",\"request_seq\":" + id + ",\"success\":false,\"command\":\""
                                + command + "\",\"message\":\"notStopped\"");
                    } else {
                        answer(id, command, "{\"stackFrames\":[" + (entered ? frame : held) + "],\"totalFrames\":1}");
                        justLetRun = false;
                    }
                }
                case "threads" -> answer(id, command, "{\"threads\":[{\"id\":1,\"name\":\"tally\"}]}");
                case "scopes" -> answer(id, command, "{\"scopes\":[]}");
                case "setBreakpoints" -> answer(id, command, "{\"breakpoints\":[]}");
                case "continue" -> {
                    answer(id, command, "{\"allThreadsContinued\":true}");
                    entered = true;
                    running = !stopsAgain;
                    justLetRun = running; // GDB answers the next stack trace as if it were still stopped
                    if (stopsAgain) {
                        stopped("breakpoint");
                    }
                }
                case "pause" -> {
                    answer(id, command, "{}");
                    if (running && !justLetRun) {
                        running = false;
                        stopped("pause");
                    }
                    justLetRun = false; // GDB drops a pause that comes before the program is really running
                }
                case "disconnect" -> {
                    if (ended != null) {
                        if (new ProcessBuilder("sleep", "0.7").start().waitFor() != 0) {
                            return; // killed with this, before the program was ended
                        }
                        Files.writeString(ended, "ended");
                        running = false;
                    }
                    answer(id, command, "{}");
                    if (running) {
                        Thread.currentThread().join(); // until it is killed
                    }
                    return;
                }
                default -> answer(id, command, "{}");
            }
        }
    }

    private static void stopped(String reason) {
        event("stopped", "{\"threadId\":1,\"allThreadsStopped\":true,\"reason\":\"" + reason + "\"}");
    }

    private static void answer(int id, String command, String body) {
        send("\"type\":\"response\",\"request_seq\":" + id + ",\"success\":true,\"command\":\"" + command
                + "\",\"body\":" + body);
    }

    private static void event(String name, String body) {
        send("\"type\":\"event\",\"event\":\"" + name + "\",\"body\":" + body);
    }

    private static void send(String fields) {
        String json = "{\"seq\":" + ++seq + "," + fields + "}";
        out.print("Content-Length: " + json.getBytes(StandardCharsets.UTF_8).length + "\r\n\r\n" + json);
        out.flush();
    }

    private static String group(Pattern p, String request) {
        Matcher m = p.matcher(request);
        return m.find() ? m.group(1) : "0";
    }

    /** The next message's text; null at the end of the stream. */
    private static String read(DataInputStream in) throws IOException {
        StringBuilder header = new StringBuilder();
        while (header.indexOf("\r\n\r\n") < 0) {
            int c = in.read();
            if (c < 0) {
                return null;
            }
            header.append((char) c);
        }
        Matcher m = Pattern.compile("Content-Length: (\\d+)").matcher(header);
        return m.find() ? new String(in.readNBytes(Integer.parseInt(m.group(1))), StandardCharsets.UTF_8) : null;
    }
}
