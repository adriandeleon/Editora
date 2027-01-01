package com.editora.dap;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A program that quits as {@code gdb -i dap} on a gdbserver does (measured with GDB 16.3): it answers {@code
 * disconnect} at once, and only then ends the remote program; and while that program runs it cannot quit at all.
 * Ending the program is the last step of the script that starts it ({@code RemoteGdbStopFxTest}), after this has
 * exited. Arguments: the program's source, and {@code paused} or {@code running} for what the program does once it has
 * been let run on from the server's hold.
 */
final class StandInRemoteGdb {

    private static final Pattern COMMAND = Pattern.compile("\"command\"\\s*:\\s*\"(\\w+)\"");
    private static final Pattern SEQ = Pattern.compile("\"seq\"\\s*:\\s*(\\d+)");

    private static final PrintStream OUT = new PrintStream(System.out, false, StandardCharsets.UTF_8);
    private static int seq;

    private StandInRemoteGdb() {}

    public static void main(String[] args) throws Exception {
        String frame = "{\"id\":1,\"name\":\"add\",\"line\":1,\"column\":1,\"source\":{\"path\":\"" + args[0] + "\"}}";
        String held = "{\"id\":1,\"name\":\"_start\",\"line\":0,\"column\":0}";
        boolean stopsAgain = "paused".equals(args[1]);
        boolean running = false;
        boolean entered = false;
        boolean justLetRun = false;
        int attach = 0;
        DataInputStream in = new DataInputStream(System.in);
        for (String request = read(in); request != null; request = read(in)) {
            int id = Integer.parseInt(group(SEQ, request));
            String command = group(COMMAND, request);
            switch (command) {
                case "initialize" -> {
                    answer(id, command, "{\"supportsConfigurationDoneRequest\":true}");
                    event("initialized", "{}");
                }
                case "attach" -> attach = id; // answered once configured
                case "configurationDone" -> {
                    answer(id, command, "{}");
                    answer(attach, "attach", "{}");
                    stopped("attach");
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
        OUT.print("Content-Length: " + json.getBytes(StandardCharsets.UTF_8).length + "\r\n\r\n" + json);
        OUT.flush();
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
