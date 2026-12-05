package com.editora.vfs;

import java.net.SocketAddress;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Locale;
import java.util.TreeSet;

import org.apache.sshd.client.keyverifier.KnownHostsServerKeyVerifier;
import org.apache.sshd.client.keyverifier.ServerKeyVerifier;
import org.apache.sshd.client.session.ClientSession;
import org.apache.sshd.common.util.net.SshdSocketAddress;

/**
 * MINA's {@code known_hosts} check, looking a host up by the name OpenSSH uses: lower-cased.
 *
 * <p>{@code ssh} lower-cases the host name (a {@code HostName} from {@code ~/.ssh/config} included) before it reads or
 * writes {@code known_hosts}, and Debian and Ubuntu write the entries hashed ({@code HashKnownHosts yes}): an HMAC of
 * {@code adrians-macbook-pro.local}, or {@code [host]:port} off port 22. MINA matches a plain entry ignoring case, but
 * hashes the name exactly as given, so {@code HostName Adrians-MacBook-Pro.local} missed the entry ssh had written and
 * Editora asked the trust-on-first-use question about a host ssh already trusts. The {@code [host]:port} form is MINA's
 * own, and already matches ssh's.
 */
final class OpenSshKnownHostsVerifier extends KnownHostsServerKeyVerifier {

    OpenSshKnownHostsVerifier(ServerKeyVerifier unknownHost, Path knownHosts) {
        super(unknownHost, knownHosts);
    }

    /**
     * The names this host is looked up and recorded under, as MINA picks them (the address connected to, the address
     * the session reports), lower-cased as ssh does: matching then finds ssh's entries, and an entry written here is
     * the one ssh would have written.
     */
    @Override
    protected Collection<SshdSocketAddress> resolveHostNetworkIdentities(
            ClientSession session, SocketAddress remoteAddress) {
        Collection<SshdSocketAddress> names = new TreeSet<>(SshdSocketAddress.BY_HOST_AND_PORT);
        for (SshdSocketAddress name : super.resolveHostNetworkIdentities(session, remoteAddress)) {
            if (name != null) {
                names.add(new SshdSocketAddress(canonical(name.getHostName()), name.getPort()));
            }
        }
        return names;
    }

    /** A host name as ssh compares it in {@code known_hosts}. */
    static String canonical(String host) {
        return host.toLowerCase(Locale.ROOT);
    }
}
