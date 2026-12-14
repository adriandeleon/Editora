package com.editora.vfs;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.CopyOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.sshd.common.channel.Channel;
import org.apache.sshd.common.channel.ChannelFactory;
import org.apache.sshd.common.channel.RequestHandler;
import org.apache.sshd.common.file.nativefs.NativeFileSystemFactory;
import org.apache.sshd.common.file.virtualfs.VirtualFileSystemFactory;
import org.apache.sshd.common.session.ConnectionService;
import org.apache.sshd.common.session.Session;
import org.apache.sshd.common.session.helpers.AbstractSession;
import org.apache.sshd.common.util.buffer.Buffer;
import org.apache.sshd.common.util.buffer.BufferUtils;
import org.apache.sshd.server.Environment;
import org.apache.sshd.server.ExitCallback;
import org.apache.sshd.server.SshServer;
import org.apache.sshd.server.channel.ChannelSession;
import org.apache.sshd.server.channel.ChannelSessionFactory;
import org.apache.sshd.server.command.Command;
import org.apache.sshd.server.forward.AcceptAllForwardingFilter;
import org.apache.sshd.server.forward.DirectTcpipFactory;
import org.apache.sshd.server.keyprovider.SimpleGeneratorHostKeyProvider;
import org.apache.sshd.server.session.ServerSession;
import org.apache.sshd.sftp.SftpModuleProperties;
import org.apache.sshd.sftp.common.SftpConstants;
import org.apache.sshd.sftp.server.FileHandle;
import org.apache.sshd.sftp.server.Handle;
import org.apache.sshd.sftp.server.SftpEventListener;
import org.apache.sshd.sftp.server.SftpSubsystem;
import org.apache.sshd.sftp.server.SftpSubsystemFactory;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Test-owned SFTP server with a chroot and deterministic faults at safe-replacement stages. */
public final class EmbeddedSftpFixture implements AutoCloseable {

    public enum Fault {
        NONE,
        CREATE,
        WRITE,
        MOVE
    }

    public record StageBlock(CountDownLatch staged, CountDownLatch release) {}

    /** A held {@code stat} request: {@code arrived} once the server has it, answered once {@code release} opens. */
    public record StatHold(CountDownLatch arrived, CountDownLatch release) {}

    /** The holds the next {@code stat} requests take, in order (see {@link #holdNextStats}). */
    private final Queue<StatHold> statHolds = new ConcurrentLinkedQueue<>();

    private final Path serverRoot;
    private final SshServer server;
    private final RemoteFileSystems fileSystems;
    private final RemoteConnection connection;
    private final AtomicReference<Fault> fault = new AtomicReference<>(Fault.NONE);
    private final AtomicReference<StageBlock> stageBlock = new AtomicReference<>();
    private final AtomicBoolean stageHeld = new AtomicBoolean();

    private final AtomicBoolean reportLinkCounts = new AtomicBoolean();

    private volatile Path remoteRoot;

    /**
     * Every process the shell mode started. A real SSH server leaves them running when it stops, and so does
     * this one while it is up; {@link #close} ends them, so no test leaves programs behind for the next.
     */
    private static final List<Process> STARTED = new CopyOnWriteArrayList<>();

    /** Every command line the server was asked to run (real-shell mode), in order. */
    private final List<String> commands = new CopyOnWriteArrayList<>();

    /** A command line containing this is never run: the connection drops as it arrives (see {@link #dropConnectionOnCommand}). */
    private final AtomicReference<String> dropOnCommand = new AtomicReference<>();

    /** How many of the next commands get a channel that closes before they start (see {@link #closeBeforeStart}). */
    private final AtomicInteger closeBeforeStart = new AtomicInteger();

    /** What those channels print on stderr before closing, or null for nothing. */
    private volatile String closeBeforeStartSays;

    /** The account's home directory on the host (real-shell mode): commands run with {@code HOME} here. */
    private final Path home;

    private final AtomicInteger logins = new AtomicInteger();

    /** Keep-alive requests the server has received (each answered by the server's own handler after this count). */
    private final AtomicInteger keepAlives = new AtomicInteger();

    /** Session channels (a shell command, SFTP) the server opened, and those whose close the client asked for. */
    private final AtomicInteger channelsOpened = new AtomicInteger();

    private final AtomicInteger channelsClosedByClient = new AtomicInteger();

    /** When set, the server never answers a client's close of a channel, like a host that cannot be reached any more. */
    private final AtomicBoolean ignoreChannelCloses = new AtomicBoolean();

    private EmbeddedSftpFixture(Path base, boolean realShell) throws Exception {
        serverRoot = Files.createDirectories(base.resolve("remote-root")).toRealPath();
        home = Files.createDirectories(base.resolve("remote-home")).toRealPath();
        SftpSubsystemFactory sftp = new LinkCountingSubsystemFactory();
        sftp.addSftpEventListener(new FaultListener());
        server = SshServer.setUpDefaultServer();
        server.setHost("127.0.0.1");
        server.setPort(0);
        server.setKeyPairProvider(new SimpleGeneratorHostKeyProvider(base.resolve("host-key.ser")));
        server.setPasswordAuthenticator((user, password, session) -> {
            logins.incrementAndGet(); // every password checked (keyboard-interactive answers come here too)
            return true;
        });
        if (realShell) {
            // No chroot, so a path means the same file to SFTP and to the commands the server runs.
            server.setFileSystemFactory(NativeFileSystemFactory.INSTANCE);
            server.setForwardingFilter(AcceptAllForwardingFilter.INSTANCE);
            server.setCommandFactory((channel, command) -> {
                commands.add(command);
                String needle = dropOnCommand.get();
                if (needle != null && command.contains(needle) && dropOnCommand.compareAndSet(needle, null)) {
                    // Off the server's own thread: closing the session from inside its command factory is not safe.
                    Thread.ofVirtual().start(this::dropConnection);
                    return new ShellCommand("sleep 30", home);
                }
                if (closeBeforeStart.getAndUpdate(n -> Math.max(0, n - 1)) > 0) {
                    String says = closeBeforeStartSays; // the channel closes before the command ran
                    return new ShellCommand(
                            says == null ? "exit 0" : "printf '%s\\n' '" + says + "' >&2; exit 1", home);
                }
                return new ShellCommand(command, home);
            });
        } else {
            server.setFileSystemFactory(new VirtualFileSystemFactory(serverRoot));
        }
        server.setSubsystemFactories(List.of(sftp));
        server.setChannelFactories(List.of(new CountingChannelFactory(), DirectTcpipFactory.INSTANCE));
        List<RequestHandler<ConnectionService>> global = new ArrayList<>();
        global.add((service, request, wantReply, buffer) -> {
            if (request.startsWith("keepalive@")) {
                keepAlives.incrementAndGet();
            }
            return RequestHandler.Result.Unsupported; // the next handler answers
        });
        if (server.getGlobalRequestHandlers() != null) {
            global.addAll(server.getGlobalRequestHandlers());
        }
        server.setGlobalRequestHandlers(global);
        server.start();

        connection = new RemoteConnection(
                "127.0.0.1",
                server.getPort(),
                "tester",
                RemoteConnection.AuthMethod.PASSWORD,
                "",
                "fixture",
                realShell ? serverRoot.toString() : "/");
        fileSystems = new RemoteFileSystems((host, port, keyType, fingerprint) -> true, base.resolve("known_hosts"));
        connect();
    }

    public static EmbeddedSftpFixture start(Path base) throws Exception {
        return new EmbeddedSftpFixture(base, false);
    }

    /**
     * A server that also <b>runs commands</b>, with a real {@code /bin/sh}, the way an SSH server hands a
     * command line to the account's shell. Its files are not chrooted: the remote root is {@code base}'s own
     * directory, so what a command sees is what SFTP sees. POSIX only.
     */
    public static EmbeddedSftpFixture startWithShell(Path base) throws Exception {
        return new EmbeddedSftpFixture(base, true);
    }

    /**
     * Another window's connection engine for this server: its own {@code known_hosts}, a throwaway one,
     * and a host-key prompt that says yes — never the user's own file, never a dialog. The caller shuts it down.
     */
    public RemoteFileSystems newEngine(Path base) {
        return new RemoteFileSystems((host, port, keyType, fingerprint) -> true, base.resolve("known_hosts-2"));
    }

    /** How many times a client has logged in to this server (password or keyboard-interactive). */
    public int logins() {
        return logins.get();
    }

    /** How many keep-alive requests the server has received so far. */
    public int keepAlives() {
        return keepAlives.get();
    }

    /** How many session channels (commands, SFTP) clients have opened on this server. */
    public int channelsOpened() {
        return channelsOpened.get();
    }

    /**
     * How many of those channels a client closed by telling the server ({@code SSH_MSG_CHANNEL_CLOSE} before the
     * server closed it), rather than by dropping the connection under it.
     */
    public int channelsClosedByClient() {
        return channelsClosedByClient.get();
    }

    /** From now on the server never answers a client's close of a channel (see {@link #channelsClosedByClient}). */
    public void ignoreChannelCloses() {
        ignoreChannelCloses.set(true);
    }

    public List<String> commands() {
        return commands;
    }

    public RemoteFileSystems fileSystems() {
        return fileSystems;
    }

    public RemoteConnection connection() {
        return connection;
    }

    /**
     * The host account's home in real-shell mode — a folder of the test's own, so what a command keeps in
     * {@code ~} (a cache, a workspace) never lands in the home of whoever runs the tests.
     */
    public Path home() {
        return home;
    }

    public Path serverPath(String relative) {
        return serverRoot.resolve(relative);
    }

    public Path remotePath(String relative) {
        return remoteRoot.resolve(relative);
    }

    public void fault(Fault next) {
        fault.set(next == null ? Fault.NONE : next);
    }

    /**
     * Holds each of the next {@code count} {@code stat} requests before the server answers it, until its own
     * {@link StatHold#release} opens. The server answers one connection's requests in order, so a held one also holds
     * those behind it.
     */
    public List<StatHold> holdNextStats(int count) {
        List<StatHold> holds = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            StatHold hold = new StatHold(new CountDownLatch(1), new CountDownLatch(1));
            holds.add(hold);
            statHolds.add(hold);
        }
        return holds;
    }

    public StageBlock holdAfterNextStagedWrite() {
        StageBlock block = new StageBlock(new CountDownLatch(1), new CountDownLatch(1));
        stageHeld.set(false);
        stageBlock.set(block);
        return block;
    }

    /**
     * Makes the server speak SFTP protocol {@code version} and reconnects. The embedded server and client
     * agree on version 6 by default; OpenSSH — what a real connection almost always reaches — speaks 3, whose
     * attributes and directory listings differ (numeric owners, {@code ls -l} long names).
     */
    public Path speakProtocolVersion(int version) throws Exception {
        SftpModuleProperties.SFTP_VERSION.set(server, version);
        disconnect();
        return reconnect();
    }

    /**
     * Makes the server send {@code SSH_FILEXFER_ATTR_LINK_COUNT} in its protocol-6 attributes, as the
     * protocol allows and other servers do. MINA's own server never sends it.
     */
    public void reportLinkCounts() {
        reportLinkCounts.set(true);
    }

    public void disconnect() {
        fileSystems.disconnect(connection.id());
    }

    /**
     * Loses the connection the way a network does: the server drops every session at once, without the
     * client asking. Unlike {@link #disconnect} the engine still holds the filesystem, now closed.
     */
    public void dropConnection() {
        for (var session : server.getActiveSessions()) {
            session.close(true);
        }
    }

    /**
     * The next command whose line contains {@code needle} is not run: the connection drops as it arrives, so
     * the client loses it while still starting the command — the moment a network failure can otherwise only
     * hit by chance.
     */
    public void dropConnectionOnCommand(String needle) {
        dropOnCommand.set(needle);
    }

    /**
     * The next {@code count} commands are not run: each one's channel closes at once, saying nothing — what
     * dropbear 2022.82 to 2024.85 does now and then when channels open and close at the same time.
     */
    public void closeBeforeStart(int count) {
        closeBeforeStart(count, null);
    }

    /** As {@link #closeBeforeStart(int)}, each channel first printing {@code says} on stderr (no quotes in it). */
    public void closeBeforeStart(int count, String says) {
        closeBeforeStartSays = says;
        closeBeforeStart.set(count);
    }

    public Path reconnect() throws Exception {
        connect();
        return remoteRoot;
    }

    private void connect() throws Exception {
        AtomicReference<RemoteFileSystems.Result> result = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        fileSystems.connect(connection, "password".toCharArray(), connected -> {
            result.set(connected);
            done.countDown();
        });
        assertTrue(done.await(30, TimeUnit.SECONDS), "embedded SFTP connection should complete");
        RemoteFileSystems.Result connected = result.get();
        assertNotNull(connected);
        assertTrue(connected.ok(), connected.error());
        remoteRoot = connected.root();
    }

    @Override
    public void close() throws Exception {
        StageBlock block = stageBlock.getAndSet(null);
        if (block != null) {
            block.release().countDown();
        }
        for (StatHold hold; (hold = statHolds.poll()) != null; ) {
            hold.release().countDown();
        }
        fileSystems.shutdown().get(30, TimeUnit.SECONDS); // its connections closed before the server stops
        awaitConnectionsEnded(); // false only for a session another engine keeps
        server.stop(true);
        for (Process p : STARTED) {
            p.descendants().forEach(ProcessHandle::destroyForcibly);
            p.destroyForcibly();
        }
        STARTED.clear();
    }

    /**
     * Waits (at most 10 s) until the server has seen the end of each connection: a server session closes itself once
     * it reads that end, after a client closed its channels with the server ({@link #channelsClosedByClient}) and
     * then the connection. True when every one ended.
     *
     * <p>{@link #close} waits for it before it stops the server. Stopping it first raced the server's last read, as
     * stopping the client raced the server's last data (see {@code RemoteFileSystems.shutdown}): the JDK reads on its
     * channel group's own thread and then hands the read to the server's pool, which {@code server.stop} shuts with
     * the group, and a read handed over after that throws {@code IllegalStateException: Executor has been shut down}
     * on an {@code InnocuousThread}. A session that closed on reading the end has already handed that read over. A
     * session another engine still holds stays open past the wait; its client sends nothing, so no read is in flight
     * when {@code server.stop} closes it.
     */
    public boolean awaitConnectionsEnded() throws InterruptedException {
        return awaitConnectionsEnded(server);
    }

    /**
     * {@link #awaitConnectionsEnded()} for a test's own {@code server}: called after the engine connected to it has
     * shut down ({@code RemoteFileSystems.shutdown().get(...)}) and before {@code server.stop}, so the server is not
     * still taking that connection's end in while it stops. True when nothing was left open.
     */
    public static boolean awaitConnectionsEnded(SshServer server) throws InterruptedException {
        if (!server.isStarted()) {
            return true;
        }
        List<AbstractSession> open = server.getActiveSessions();
        CountDownLatch closed = new CountDownLatch(open.size());
        open.forEach(session -> session.addCloseFutureListener(future -> closed.countDown()));
        return closed.await(10, TimeUnit.SECONDS);
    }

    /** The stock session channel, counted (see {@link #channelsClosedByClient}). */
    private final class CountingChannelFactory implements ChannelFactory {

        @Override
        public String getName() {
            return ChannelSessionFactory.INSTANCE.getName();
        }

        @Override
        public Channel createChannel(Session session) {
            channelsOpened.incrementAndGet();
            return new ChannelSession() {
                @Override
                public void handleClose() throws IOException {
                    if (gracefulState.get() == GracefulState.Opened) { // the client's close, not its answer to ours
                        channelsClosedByClient.incrementAndGet();
                        if (ignoreChannelCloses.get()) {
                            return;
                        }
                    }
                    super.handleClose();
                }
            };
        }
    }

    /**
     * One command line run by a real {@code /bin/sh}. On Linux it is started through {@code setsid}, so it
     * leads its own session and process group as it does under OpenSSH. Like OpenSSH, closing the channel
     * signals nobody.
     */
    private static final class ShellCommand implements Command {
        private final String commandLine;
        private final Path home;
        private InputStream in;
        private OutputStream out;
        private OutputStream err;
        private ExitCallback exit;
        private volatile Process process;

        ShellCommand(String commandLine, Path home) {
            this.commandLine = commandLine;
            this.home = home;
        }

        @Override
        public void setInputStream(InputStream in) {
            this.in = in;
        }

        @Override
        public void setOutputStream(OutputStream out) {
            this.out = out;
        }

        @Override
        public void setErrorStream(OutputStream err) {
            this.err = err;
        }

        @Override
        public void setExitCallback(ExitCallback callback) {
            this.exit = callback;
        }

        @Override
        public void start(ChannelSession channel, Environment env) throws IOException {
            boolean linux =
                    System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("linux");
            List<String> argv =
                    linux ? List.of("setsid", "/bin/sh", "-c", commandLine) : List.of("/bin/sh", "-c", commandLine);
            ProcessBuilder builder = new ProcessBuilder(argv);
            builder.environment().put("HOME", home.toString());
            builder.environment().remove("XDG_CACHE_HOME");
            Process started = builder.start();
            process = started;
            STARTED.add(started);
            Thread stdout = pump(started.getInputStream(), out, false);
            Thread stderr = pump(started.getErrorStream(), err, false);
            pump(in, started.getOutputStream(), true);
            Thread.ofVirtual().start(() -> {
                try {
                    int code = started.waitFor();
                    stdout.join(2000);
                    stderr.join(2000);
                    exit.onExit(code);
                } catch (InterruptedException e) {
                    exit.onExit(-1);
                }
            });
        }

        private static Thread pump(InputStream from, OutputStream to, boolean closeTarget) {
            return Thread.ofVirtual().start(() -> {
                byte[] buffer = new byte[8192];
                try {
                    int n;
                    while ((n = from.read(buffer)) != -1) {
                        to.write(buffer, 0, n);
                        to.flush();
                    }
                } catch (IOException gone) {
                    // one side closed: stop pumping
                } finally {
                    if (closeTarget) {
                        try {
                            to.close();
                        } catch (IOException ignored) {
                            // already closed
                        }
                    }
                }
            });
        }

        @Override
        public void destroy(ChannelSession channel) {
            // Deliberately nothing: an SSH server does not kill the command when its channel closes.
        }
    }

    private static boolean staged(Path path) {
        Path name = path == null ? null : path.getFileName();
        return name != null && name.toString().endsWith(".editora-tmp");
    }

    /** The stock subsystem, plus the protocol-6 link-count field when {@link #reportLinkCounts()} asked. */
    private final class LinkCountingSubsystemFactory extends SftpSubsystemFactory {

        @Override
        public Command createSubsystem(ChannelSession channel) throws IOException {
            SftpSubsystem subsystem = new SftpSubsystem(channel, this) {
                @Override
                protected void writeAttrs(Buffer buffer, Map<String, ?> attributes) {
                    int start = buffer.wpos();
                    super.writeAttrs(buffer, attributes);
                    int flags = (int) BufferUtils.getUInt(buffer.array(), start, Integer.BYTES);
                    if (reportLinkCounts.get()
                            && getVersion() >= SftpConstants.SFTP_V6
                            && (flags & SftpConstants.SSH_FILEXFER_ATTR_EXTENDED) == 0
                            && attributes.get("nlink") instanceof Number links) {
                        // link-count follows every field the stock writer emits (it has no extended ones here).
                        BufferUtils.putUInt(
                                (flags | SftpConstants.SSH_FILEXFER_ATTR_LINK_COUNT) & 0xFFFFFFFFL,
                                buffer.array(),
                                start,
                                Integer.BYTES);
                        buffer.putInt(links.intValue());
                    }
                }
            };
            getRegisteredListeners().forEach(subsystem::addSftpEventListener);
            return subsystem;
        }
    }

    private final class FaultListener implements SftpEventListener {

        @Override
        public void received(ServerSession session, int type, int id) throws IOException {
            if (type != SftpConstants.SSH_FXP_STAT && type != SftpConstants.SSH_FXP_LSTAT) {
                return;
            }
            StatHold hold = statHolds.poll();
            if (hold == null) {
                return;
            }
            hold.arrived().countDown();
            try {
                if (!hold.release().await(30, TimeUnit.SECONDS)) {
                    throw new IOException("timed out holding a stat request");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("held stat request interrupted", e);
            }
        }

        @Override
        public void opening(ServerSession session, String remoteHandle, Handle localHandle) throws IOException {
            if (fault.get() == Fault.CREATE
                    && localHandle instanceof FileHandle fileHandle
                    && staged(fileHandle.getFile())) {
                throw new IOException("injected remote create failure");
            }
        }

        @Override
        public void creating(ServerSession session, Path path, Map<String, ?> attrs) throws IOException {
            if (fault.get() == Fault.CREATE && staged(path)) {
                throw new IOException("injected remote create failure");
            }
        }

        @Override
        public void writing(
                ServerSession session,
                String remoteHandle,
                FileHandle localHandle,
                long offset,
                byte[] data,
                int off,
                int len)
                throws IOException {
            if (fault.get() == Fault.WRITE && staged(localHandle.getFile())) {
                throw new IOException("injected remote write failure");
            }
        }

        @Override
        public void written(
                ServerSession session,
                String remoteHandle,
                FileHandle localHandle,
                long offset,
                byte[] data,
                int off,
                int len,
                Throwable thrown)
                throws IOException {
            StageBlock block = stageBlock.get();
            if (thrown != null
                    || block == null
                    || !staged(localHandle.getFile())
                    || !stageHeld.compareAndSet(false, true)) {
                return;
            }
            block.staged().countDown();
            try {
                if (!block.release().await(10, TimeUnit.SECONDS)) {
                    throw new IOException("timed out holding staged remote write");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("staged remote write interrupted", e);
            } finally {
                stageBlock.compareAndSet(block, null);
            }
        }

        @Override
        public void moving(ServerSession session, Path source, Path target, Collection<CopyOption> options)
                throws IOException {
            if (fault.get() == Fault.MOVE && staged(source)) {
                throw new IOException("injected remote move failure");
            }
        }
    }
}
