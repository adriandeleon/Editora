package com.editora.terminal;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.base.Os;
import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;

/**
 * Puts a program's notification (OSC 9, OSC 777) on the desktop.
 *
 * <p>JavaFX has no notification API, and AWT — which has {@code SystemTray} — is off the table (see {@code App.main}).
 * Every platform has a command that does it, so this runs that: {@code notify-send} on Linux, or the session bus
 * directly through {@code gdbus} where libnotify's tool is not installed; {@code osascript} on macOS; a PowerShell
 * toast on Windows.
 *
 * <p><b>The text never becomes code.</b> A notification is written by whatever program is running, which can be one on
 * the far side of an {@code ssh}, so its title and body are treated as hostile: they reach {@code notify-send} and
 * {@code osascript} as arguments of their own (osascript reads them from {@code argv} in a fixed script), and
 * PowerShell through environment variables a fixed script reads. For {@code gdbus}, which parses its arguments as
 * GVariant text, they are quoted as GVariant strings — data, in a format that has no way to run anything.
 *
 * <p>Off the FX thread, on one worker, so a slow or missing notification daemon delays nothing. Ported from Termina.
 *
 * <p><b>A click.</b> {@link #post(String, String, String, Runnable)} also runs a callback when the user clicks the
 * notification, where the platform reports it (the ADE's, ADE UI/UX review 2026-12-11, W5): on Linux through
 * {@code notify-send}'s default action ({@code --action}, libnotify 0.7.10 and later), which prints the action's name
 * once the notification is clicked; on Windows through the toast's {@code Activated} event, which the toast's PowerShell
 * waits for. Both wait, so they run on threads of their own, never the worker the plain notifications queue on. macOS's
 * {@code osascript}, {@code gdbus} and an older {@code notify-send} report no click: there the notification is posted as
 * {@link #post(String, String)} posts it. The two-argument {@code post} is unchanged.
 */
public final class DesktopNotifier {

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "editora-desktop-notifier");
        thread.setDaemon(true);
        return thread;
    });

    private static final String APP = "Editora";

    /** "off" posts nothing (the tests set it: a test's terminal or agent must not reach the developer's desktop). */
    static final String PROPERTY = "editora.desktopNotifications";

    /** The environment variables the Windows script reads the text from. */
    static final String TITLE_VARIABLE = "EDITORA_NOTIFY_TITLE";

    static final String BODY_VARIABLE = "EDITORA_NOTIFY_BODY";

    /**
     * Toasts need an application identity, which an unpackaged app does not have; PowerShell's own is registered on
     * every Windows 10 and 11 machine, so the toast is shown as PowerShell's.
     */
    private static final String WINDOWS_SCRIPT = String.join(
            "\n",
            "$ErrorActionPreference = 'Stop'",
            "[Windows.UI.Notifications.ToastNotificationManager, Windows.UI.Notifications, ContentType = WindowsRuntime] > $null",
            "$template = [Windows.UI.Notifications.ToastNotificationManager]::GetTemplateContent([Windows.UI.Notifications.ToastTemplateType]::ToastText02)",
            "$text = $template.GetElementsByTagName('text')",
            "$text.Item(0).AppendChild($template.CreateTextNode($env:" + TITLE_VARIABLE + ")) > $null",
            "$text.Item(1).AppendChild($template.CreateTextNode($env:" + BODY_VARIABLE + ")) > $null",
            "$toast = [Windows.UI.Notifications.ToastNotification]::new($template)",
            "$app = '{1AC14E77-02E7-4E5D-B744-2EB1AE5198B7}\\WindowsPowerShell\\v1.0\\powershell.exe'",
            "[Windows.UI.Notifications.ToastNotificationManager]::CreateToastNotifier($app).Show($toast)");

    /** How long a clickable notification is waited on before its program is stopped: ten minutes. */
    static final int CLICK_WAIT_SECONDS = 600;

    /**
     * The toast of {@link #WINDOWS_SCRIPT} that also waits for a click: its {@code Activated} event, registered before
     * it shows, prints {@code activated}; a dismissal or {@link #CLICK_WAIT} without either prints nothing.
     */
    private static final String WINDOWS_CLICK_SCRIPT = String.join(
            "\n",
            "$ErrorActionPreference = 'Stop'",
            "[Windows.UI.Notifications.ToastNotificationManager, Windows.UI.Notifications, ContentType = WindowsRuntime] > $null",
            "$template = [Windows.UI.Notifications.ToastNotificationManager]::GetTemplateContent([Windows.UI.Notifications.ToastTemplateType]::ToastText02)",
            "$text = $template.GetElementsByTagName('text')",
            "$text.Item(0).AppendChild($template.CreateTextNode($env:" + TITLE_VARIABLE + ")) > $null",
            "$text.Item(1).AppendChild($template.CreateTextNode($env:" + BODY_VARIABLE + ")) > $null",
            "$template.DocumentElement.SetAttribute('launch', 'editora') > $null",
            "$toast = [Windows.UI.Notifications.ToastNotification]::new($template)",
            "Register-ObjectEvent -InputObject $toast -EventName Activated -SourceIdentifier EditoraActivated > $null",
            "Register-ObjectEvent -InputObject $toast -EventName Dismissed -SourceIdentifier EditoraDismissed > $null",
            "$app = '{1AC14E77-02E7-4E5D-B744-2EB1AE5198B7}\\WindowsPowerShell\\v1.0\\powershell.exe'",
            "[Windows.UI.Notifications.ToastNotificationManager]::CreateToastNotifier($app).Show($toast)",
            "$event = Wait-Event -Timeout " + (CLICK_WAIT_SECONDS - 10),
            "if ($event -and $event.SourceIdentifier -eq 'EditoraActivated') { 'activated' }");

    /** What a clickable notification prints when it was clicked: notify-send's action name, or the toast's word. */
    static final String CLICKED_LINUX = "default";

    static final String CLICKED_WINDOWS = "activated";

    /** How to post one notification: a command line, and environment variables to add to it. */
    record Command(List<String> argv, Map<String, String> environment) {}

    /** Threads for the notifications that wait for a click: each waits up to {@link #CLICK_WAIT_SECONDS}. */
    private static final ExecutorService CLICK_WAITERS = Executors.newCachedThreadPool(runnable -> {
        Thread thread = new Thread(runnable, "editora-notification-click");
        thread.setDaemon(true);
        return thread;
    });

    /** Whether this machine's notify-send takes {@code --action}: asked once, on first use. */
    private static volatile @Nullable Boolean notifySendActions;

    private DesktopNotifier() {}

    /**
     * The command that posts a notification on this platform, or null where there is none to run. Pure, so each
     * platform's command — and that the text stays out of the code — is tested.
     *
     * @param os the operating system to post on
     * @param find a program's absolute path, or null when it is not installed
     */
    static @Nullable Command command(Os.Kind os, String title, String body, Function<String, @Nullable Path> find) {
        if (os == Os.Kind.MAC) {
            return new Command(
                    List.of(
                            "/usr/bin/osascript",
                            "-e",
                            "on run argv",
                            "-e",
                            "display notification (item 2 of argv) with title (item 1 of argv)",
                            "-e",
                            "end run",
                            title,
                            body),
                    Map.of());
        }
        if (os == Os.Kind.WINDOWS) {
            String encoded = Base64.getEncoder().encodeToString(WINDOWS_SCRIPT.getBytes(StandardCharsets.UTF_16LE));
            return new Command(
                    List.of("powershell.exe", "-NoProfile", "-NonInteractive", "-EncodedCommand", encoded),
                    Map.of(TITLE_VARIABLE, title, BODY_VARIABLE, body));
        }
        // The freedesktop servers read a subset of HTML in the body; a program's text is text.
        body = markupEscaped(body);
        Path notifySend = find.apply("notify-send");
        if (notifySend != null) {
            // "--" so a title beginning with a dash is a title and not an option.
            return new Command(List.of(notifySend.toString(), "--app-name=" + APP, "--", title, body), Map.of());
        }
        Path gdbus = find.apply("gdbus");
        if (gdbus != null) {
            return new Command(
                    List.of(
                            gdbus.toString(),
                            "call",
                            "--session",
                            "--dest",
                            "org.freedesktop.Notifications",
                            "--object-path",
                            "/org/freedesktop/Notifications",
                            "--method",
                            "org.freedesktop.Notifications.Notify",
                            // Without it the timeout's "-1" is read as an option, and gdbus prints its usage and posts
                            // nothing — silently, from here.
                            "--",
                            "'" + APP + "'",
                            "0",
                            "''",
                            gvariantString(title),
                            gvariantString(body),
                            "@as []",
                            "@a{sv} {}",
                            "-1"),
                    Map.of());
        }
        return null;
    }

    /** Text for a freedesktop notification body, which a server may read as markup. */
    static String markupEscaped(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /**
     * The command that posts a notification on this platform and waits for a click on it, or null where a click is not
     * reported (macOS, {@code gdbus}, a {@code notify-send} without {@code --action}): then post it as {@link #command}
     * does. {@code action} names the click, where the server shows it ("Open"). Pure.
     *
     * @param notifySendActions whether the {@code notify-send} found takes {@code --action}
     */
    static @Nullable Command clickable(
            Os.Kind os,
            String title,
            String body,
            String action,
            Function<String, @Nullable Path> find,
            boolean notifySendActions) {
        if (os == Os.Kind.WINDOWS) {
            String encoded =
                    Base64.getEncoder().encodeToString(WINDOWS_CLICK_SCRIPT.getBytes(StandardCharsets.UTF_16LE));
            return new Command(
                    List.of("powershell.exe", "-NoProfile", "-NonInteractive", "-EncodedCommand", encoded),
                    Map.of(TITLE_VARIABLE, title, BODY_VARIABLE, body));
        }
        if (os == Os.Kind.MAC || !notifySendActions) {
            return null;
        }
        Path notifySend = find.apply("notify-send");
        if (notifySend == null) {
            return null;
        }
        // The default action is what a click on the notification's body runs; notify-send prints its name.
        return new Command(
                List.of(
                        notifySend.toString(),
                        "--app-name=" + APP,
                        "--action=" + CLICKED_LINUX + "=" + action,
                        "--wait",
                        "--",
                        title,
                        markupEscaped(body)),
                Map.of());
    }

    /** Whether a clickable notification's program, which printed {@code out}, says it was clicked. Pure. */
    static boolean clicked(Os.Kind os, @Nullable String out) {
        if (out == null) {
            return false;
        }
        String said = out.strip();
        return os == Os.Kind.WINDOWS ? said.endsWith(CLICKED_WINDOWS) : said.equals(CLICKED_LINUX);
    }

    /** Whether notify-send's help, {@code help}, lists {@code --action} (libnotify 0.7.10 and later). Pure. */
    static boolean takesActions(@Nullable String help) {
        return help != null && help.contains("--action");
    }

    /** A string as GVariant text: single-quoted, with the quote and the backslash escaped. */
    static String gvariantString(String text) {
        StringBuilder out = new StringBuilder(text.length() + 2).append('\'');
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\' || c == '\'') out.append('\\');
            out.append(c);
        }
        return out.append('\'').toString();
    }

    private static final Logger LOG = Logger.getLogger(DesktopNotifier.class.getName());

    /**
     * Posts a notification, later and off the FX thread. A failure never reaches the caller (the notification
     * was a courtesy, and the tab is still marked), but it is written to the log, so "why did nothing appear"
     * has an answer in the Debug Log: no program to run, one that could not start, the timeout, a bad exit.
     */
    public static void post(String title, String body) {
        if ("off".equals(System.getProperty(PROPERTY))) {
            return;
        }
        WORKER.execute(() -> {
            Command command = command(Os.current(), title.isBlank() ? APP : title, body, PrimarySelection::find);
            if (command == null) {
                LOG.warning("Desktop notification not shown: no notify-send or gdbus on the PATH");
                return;
            }
            try {
                // The user's locale: the text is theirs to read, in whatever script it was written.
                ProcessRunner.Result result = ProcessRunner.runInUserLocale(
                        null, Duration.ofSeconds(5), command.argv(), command.environment());
                String failure = failure(command.argv().get(0), result);
                if (failure != null) {
                    LOG.warning(failure);
                }
            } catch (RuntimeException e) {
                // No daemon, no tool, a sandbox that refuses the bus.
                LOG.log(
                        Level.WARNING,
                        "Desktop notification not shown: " + command.argv().get(0),
                        e);
            }
        });
    }

    /**
     * Posts a notification as {@link #post(String, String)} does, and runs {@code clicked} (on a thread of the
     * notifier's) when the user clicks it, where the platform reports a click (see the class comment); elsewhere it is
     * a plain notification and {@code clicked} never runs. {@code action} names the click where the server shows it.
     */
    public static void post(String title, String body, String action, Runnable clicked) {
        if ("off".equals(System.getProperty(PROPERTY))) {
            return;
        }
        String shownTitle = title.isBlank() ? APP : title;
        CLICK_WAITERS.execute(() -> {
            Os.Kind os = Os.current();
            Command command = clickable(os, shownTitle, body, action, PrimarySelection::find, notifySendTakesActions());
            if (command == null) {
                post(title, body);
                return;
            }
            try {
                ProcessRunner.Result result = ProcessRunner.runInUserLocale(
                        null, Duration.ofSeconds(CLICK_WAIT_SECONDS), command.argv(), command.environment());
                if (!result.ok() && !result.timedOut()) {
                    String failure = failure(command.argv().get(0), result);
                    if (failure != null) {
                        LOG.warning(failure);
                    }
                    return;
                }
                if (clicked(os, result.out())) {
                    clicked.run();
                }
            } catch (RuntimeException e) {
                LOG.log(
                        Level.WARNING,
                        "Desktop notification not shown: " + command.argv().get(0),
                        e);
            }
        });
    }

    /** Whether this machine's notify-send takes {@code --action}; false without one. Asked once. */
    private static boolean notifySendTakesActions() {
        Boolean known = notifySendActions;
        if (known != null) {
            return known;
        }
        Path notifySend = Os.current() == Os.Kind.LINUX ? PrimarySelection.find("notify-send") : null;
        boolean takes = false;
        if (notifySend != null) {
            try {
                ProcessRunner.Result help = ProcessRunner.runInUserLocale(
                        null, Duration.ofSeconds(5), List.of(notifySend.toString(), "--help"), Map.of());
                takes = takesActions(help.out());
            } catch (RuntimeException e) {
                LOG.log(Level.FINE, "notify-send --help did not run", e);
            }
        }
        notifySendActions = takes;
        return takes;
    }

    /**
     * What to log for a notifier run that did not succeed, or null when it did. The notification's own text
     * is left out: it came from a program in the terminal and does not belong in a log.
     */
    static @Nullable String failure(String program, ProcessRunner.Result result) {
        if (result.ok()) {
            return null;
        }
        String prefix = "Desktop notification not shown: " + program;
        if (result.timedOut()) {
            return prefix + " did not finish in 5 s and was stopped";
        }
        String err = result.err() == null ? "" : result.err().strip();
        return prefix + " exited with " + result.exit()
                + (err.isEmpty() ? "" : ": " + err.lines().findFirst().orElse(""));
    }
}
