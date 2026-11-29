package com.editora.i18n;

import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 * Loads the English catalog before every test class whose fork has not loaded one yet. Registered for every test
 * class through {@code META-INF/services} and {@code junit-platform.properties}.
 *
 * <p>{@link Messages} starts with no catalog at all: until something calls {@link Messages#init}, {@code tr(key)}
 * answers the key itself. The app loads it at launch and the FX harness at toolkit boot, but a plain unit test
 * that asserts an English message (a multipart file that is missing, a request that failed) had only ever passed
 * because some earlier class in its fork had booted the toolkit. When the shard balancing put
 * {@code MultipartTest} before every such class, it read {@code http.multipart.notFound} instead of the message
 * (CI run 46288468313), and passed on the rerun, which comes after the whole fork; run on its own it failed every
 * time.
 */
public final class EnglishCatalog implements BeforeAllCallback {

    /** Public, with a public constructor: the service loader makes it. */
    public EnglishCatalog() {}

    @Override
    public void beforeAll(ExtensionContext context) {
        ensureLoaded();
    }

    /**
     * Loads English when no catalog is loaded yet; a catalog a test chose stays as it is.
     *
     * @return whether it loaded one
     */
    static boolean ensureLoaded() {
        if (!Messages.keys().isEmpty()) {
            return false;
        }
        Messages.init("en");
        return true;
    }
}
