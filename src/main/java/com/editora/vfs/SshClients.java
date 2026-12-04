package com.editora.vfs;

import java.time.Duration;
import java.util.List;

import org.apache.sshd.client.SshClient;
import org.apache.sshd.client.config.hosts.HostConfigEntryResolver;
import org.apache.sshd.client.session.ClientSession;
import org.apache.sshd.common.AttributeRepository;
import org.apache.sshd.common.session.Session;
import org.apache.sshd.core.CoreModuleProperties;
import org.jspecify.annotations.Nullable;

/**
 * The one {@link SshClient} every window's {@link RemoteFileSystems} connects through.
 *
 * <p>One client, not one per window, so that a logged-in session can move between windows: a session lives on
 * the client that made it, and a per-window client stopped with its window, taking every session on it along.
 * That is why a connect from one window used to log in a second time for the project's own window — once with
 * a one-time 2FA code, the second login could not succeed.
 *
 * <p>What used to differ per client still differs per window: the client's server-key check asks the engine
 * that owns the session ({@link #ENGINE}), which consults its own {@code known_hosts} and its own window's
 * prompt. The client starts with the first engine and stops when the last one shuts down.
 */
final class SshClients {

    /**
     * The engine a session belongs to. Set on the connect's context, so it is known from the session's first
     * packet (the host-key check runs during the key exchange, before the connect call returns), and on the
     * session itself once another engine adopts it.
     */
    static final AttributeRepository.AttributeKey<RemoteFileSystems> ENGINE = new AttributeRepository.AttributeKey<>();

    private static final Duration HEARTBEAT = Duration.ofSeconds(30);
    /** MINA's outer bound on a login, questions and all: past every question's own two-minute wait. */
    private static final Duration LOGIN_LIMIT = Duration.ofMinutes(15);

    private static @Nullable SshClient client;
    private static int users;

    private SshClients() {}

    /**
     * Whether a server may open a connection to {@code address} on this machine: only one to a port this client
     * asked it to forward back, and only to loopback (where a forward back always leads).
     */
    static boolean forwardedBack(
            org.apache.sshd.server.forward.TcpForwardingFilter.Type type,
            org.apache.sshd.common.util.net.SshdSocketAddress address) {
        return type == org.apache.sshd.server.forward.TcpForwardingFilter.Type.Forwarded
                && org.apache.sshd.common.util.net.SshdSocketAddress.isLoopback(address.getHostName());
    }

    /** The shared client, started if this is its first user; pair with {@link #release()}. */
    static synchronized SshClient acquire() {
        if (client == null) {
            SshClient c = SshClient.setUpDefaultClient();
            // Verify the server's host key against the owning engine's known_hosts (see RemoteFileSystems).
            // A session no engine claims is refused: there is nobody to ask and no file to check against.
            c.setServerKeyVerifier((session, address, key) -> {
                RemoteFileSystems engine = engineOf(session);
                return engine != null && engine.verifyServerKey(session, address, key);
            });
            // ~/.ssh/config as the connecting window's engine reads it (its own ~/.ssh in a test).
            c.setHostConfigEntryResolver((host, port, local, user, proxyJump, context) -> {
                RemoteFileSystems engine = context == null ? null : context.getAttribute(ENGINE);
                return engine == null
                        ? HostConfigEntryResolver.EMPTY.resolveEffectiveHost(
                                host, port, local, user, proxyJump, context)
                        : engine.resolveHost(host, port, local, user, proxyJump, context);
            });
            // The keys ssh tries when nothing names one, from the owning engine's ~/.ssh; a passphrase any key
            // needs (an IdentityFile's included) is asked for by the window whose login it is.
            c.setKeyIdentityProvider(session -> {
                RemoteFileSystems engine = session instanceof Session s ? engineOf(s) : null;
                return engine == null ? List.of() : engine.defaultKeys().loadKeys(session);
            });
            c.setFilePasswordProvider(Passphrases.INSTANCE);
            // The user's SSH agent, for an Automatic login; never forwarded to a server.
            c.setAgentFactory(AgentFactory.INSTANCE);
            // A connection to a port this client asked a server to forward back (live collaboration through an
            // SSH host) is let through to its loopback target; nothing else: no agent, no X11, and no connection a
            // server asks to open on its own.
            c.setForwardingFilter(org.apache.sshd.server.forward.ForwardingFilter.asForwardingFilter(
                    (session, requestType) -> false,
                    (session, requestType) -> false,
                    new org.apache.sshd.server.forward.TcpForwardingFilter() {
                        @Override
                        public boolean canListen(
                                org.apache.sshd.common.util.net.SshdSocketAddress address, Session session) {
                            return false;
                        }

                        @Override
                        public boolean canConnect(
                                org.apache.sshd.server.forward.TcpForwardingFilter.Type type,
                                org.apache.sshd.common.util.net.SshdSocketAddress address,
                                Session session) {
                            return forwardedBack(type, address);
                        }
                    }));
            // The login's questions (passwords, 2FA codes), put by the window that owns the session.
            c.setUserInteraction(LoginInteraction.INSTANCE);
            // RemoteFileSystems times a login out itself, leaving out the time a person spends answering; MINA's
            // own limit (two minutes, answering included) would end a login whose code took a while to find.
            CoreModuleProperties.AUTH_TIMEOUT.set(c, LOGIN_LIMIT);
            RemoteFileSystems.keepAlive(c, HEARTBEAT);
            // A language server's messages are small and wait for each other: never hold one back to fill a packet.
            CoreModuleProperties.TCP_NODELAY.set(c, true);
            c.start();
            client = c;
        }
        users++;
        return client;
    }

    /** One user is done with the client; the last one stops it, ending any session still open on it. */
    static synchronized void release() {
        if (users > 0 && --users == 0 && client != null) {
            client.stop();
            client = null;
        }
    }

    /** The engine that owns {@code session}: the one that adopted it, else the one that connected it. */
    static @Nullable RemoteFileSystems engineOf(Session session) {
        if (session == null) {
            return null;
        }
        RemoteFileSystems adopted = session.getAttribute(ENGINE);
        if (adopted != null) {
            return adopted;
        }
        AttributeRepository context = session instanceof ClientSession cs ? cs.getConnectionContext() : null;
        return context == null ? null : context.getAttribute(ENGINE);
    }
}
