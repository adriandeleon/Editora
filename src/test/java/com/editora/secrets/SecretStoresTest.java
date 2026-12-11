package com.editora.secrets;

import java.util.Optional;

import com.editora.base.Os;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Which keychain Editora picks, and the store it falls back to. Nothing here asks a keychain anything: building a
 * store only loads its library, and only {@link SecretStore#available} talks to it (SystemKeychainProbeTest does
 * that, against a keychain of its own).
 */
class SecretStoresTest {

    @Test
    void thePropertySetToNoneUsesNoKeychain() {
        String was = System.getProperty(SecretStores.PROPERTY);
        try {
            System.setProperty(SecretStores.PROPERTY, "NONE");
            assertSame(SecretStore.NONE, SecretStores.forThisMachine(), "compared without case");
        } finally {
            restore(was);
        }
    }

    @Test
    void withoutThePropertyEachPlatformGetsItsOwnKeychain() {
        String was = System.getProperty(SecretStores.PROPERTY);
        try {
            System.clearProperty(SecretStores.PROPERTY);
            String expected =
                    Os.isMac() ? "macOS Keychain" : Os.isWindows() ? "Windows Credential Manager" : "Secret Service";
            assertEquals(expected, SecretStores.forThisMachine().name());
        } finally {
            restore(was);
        }
    }

    @Test
    void theStoreOfAMachineWithoutAKeychainHoldsNothingAndRefusesAWrite() throws Exception {
        SecretStore none = SecretStore.NONE;
        assertEquals("none", none.name());
        assertFalse(none.available());
        assertEquals(Optional.empty(), none.read("ai-api-key.anthropic"));
        SecretStoreException e = assertThrows(SecretStoreException.class, () -> none.write("a", "FAKE"));
        assertEquals("no keychain", e.getMessage());
        none.delete("a"); // nothing there is not an error
    }

    private static void restore(String was) {
        if (was == null) {
            System.clearProperty(SecretStores.PROPERTY);
        } else {
            System.setProperty(SecretStores.PROPERTY, was);
        }
    }
}
