package com.editora.collab.net;

import java.io.IOException;

/** A guest's SSH key, to sign the host's challenge with. The application gives it {@code vfs.SshIdentities}. */
public interface KeySigner {

    /** The OpenSSH one-line public key. */
    String publicKey();

    /** Signs {@code data}; may ask for a passphrase or wait for the agent's approval. */
    Signed sign(byte[] data) throws IOException;

    /** A signature and its algorithm. */
    record Signed(String algorithm, byte[] signature) {}
}
