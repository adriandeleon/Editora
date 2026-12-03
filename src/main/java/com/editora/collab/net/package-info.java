/**
 * Live collaboration over the network: the host's TLS identity made in memory and pinned by the invitation
 * ({@code TlsIdentity}), framed links over a socket ({@code StreamLink}), the host's listening side with its
 * handshake and admission ({@code CollabServer}), and the guest's way in ({@code CollabConnector}). SSH keys reach it
 * only through {@code KeySigner} and {@code KeyVerifier}, so it depends on nothing in Editora but
 * {@code com.editora.collab}.
 */
@NullMarked
package com.editora.collab.net;

import org.jspecify.annotations.NullMarked;
