package com.editora.collab.net;

import org.jspecify.annotations.Nullable;

/** Checks a guest's proof that it holds an SSH key. The application gives it {@code vfs.SshIdentities}. */
@FunctionalInterface
public interface KeyVerifier {

    /**
     * The key's fingerprint ({@code SHA256:…}) if {@code signature} is {@code publicKey}'s signature over
     * {@code data} with {@code algorithm}; null if it is not, or anything is malformed.
     */
    @Nullable
    String verify(String publicKey, String algorithm, byte[] signature, byte[] data);
}
