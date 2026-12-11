package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.ServiceLoader;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code ui} opens the ADE window through the {@link AdeWindowOpener} service so that it never names {@code
 * com.editora.ade} (ArchitectureTest's package-cycle guard). The provider is registered twice: {@code module-info.java}
 * serves a launch on the module path and the jlinked app, {@code META-INF/services} a launch on the class path (the
 * fat jar, the tests). A registration missing from either would leave Open ADE failing in that kind of build only.
 */
class AdeWindowOpenerTest {

    private static final String PROVIDER = "com.editora.ade.AdeOpener";

    @Test
    void theClassPathRegistrationFindsTheAdeOpener() {
        List<String> found = ServiceLoader.load(AdeWindowOpener.class, AdeWindowOpener.class.getClassLoader()).stream()
                .map(p -> p.type().getName())
                .toList();
        assertEquals(List.of(PROVIDER), found);
        assertEquals(PROVIDER, AdeWindows.opener().getClass().getName());
    }

    @Test
    void theModuleDescriptorRegistersTheSameProvider() throws Exception {
        String module =
                Files.readString(Path.of("src/main/java/module-info.java")).replaceAll("\\s+", " ");
        assertTrue(module.contains("uses com.editora.ui.AdeWindowOpener;"), "module-info uses the service");
        assertTrue(
                module.contains("provides com.editora.ui.AdeWindowOpener with " + PROVIDER + ";"),
                "module-info provides " + PROVIDER);
        String services = Files.readString(
                        Path.of("src/main/resources/META-INF/services/" + AdeWindowOpener.class.getName()))
                .strip();
        assertEquals(PROVIDER, services, "META-INF/services names the same provider");
    }
}
