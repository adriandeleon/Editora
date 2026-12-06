package com.editora.io;

import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Downloads go through HTTPS_PROXY when it is set, as curl and npm's do (U11). */
class ProxiesTest {

    @Test
    void httpsProxyIsReadInEitherCaseAndForm() {
        var a = Proxies.fromEnvironment(Map.of("HTTPS_PROXY", "http://proxy.corp:3128"));
        assertEquals("proxy.corp", a.getHostString());
        assertEquals(3128, a.getPort());
        var b = Proxies.fromEnvironment(Map.of("https_proxy", "proxy.corp:8080"));
        assertEquals(8080, b.getPort());
        assertEquals(
                80,
                Proxies.fromEnvironment(Map.of("HTTPS_PROXY", "http://proxy.corp"))
                        .getPort());
        assertNull(Proxies.fromEnvironment(Map.of()));
        assertNull(Proxies.fromEnvironment(Map.of("HTTPS_PROXY", " ")));
    }
}
