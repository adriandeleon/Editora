package com.editora.io;

import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.URI;
import java.util.Map;

import org.jspecify.annotations.Nullable;

/**
 * Which proxy Editora's own downloads go through. {@link java.net.http.HttpClient} uses none unless told: behind a
 * corporate proxy every in-app install failed with a bare connection error, while npm-based installs, which read
 * npm's own proxy setting, worked (LSP/DAP review 2026-12-06, U11). {@code HTTPS_PROXY} (or {@code https_proxy})
 * is honoured as curl and npm honour it; otherwise the JVM's own ({@code -Dhttps.proxyHost},
 * {@code -Djava.net.useSystemProxies=true}).
 */
public final class Proxies {

    private Proxies() {}

    /** The proxy selector for {@code env} (the process environment in production). */
    public static ProxySelector selector(Map<String, String> env) {
        InetSocketAddress fromEnv = fromEnvironment(env);
        if (fromEnv != null) {
            return ProxySelector.of(fromEnv);
        }
        ProxySelector system = ProxySelector.getDefault();
        return system == null ? ProxySelector.of(null) : system;
    }

    /** The address {@code HTTPS_PROXY} names ({@code http://host:port}, or {@code host:port}), or null. Pure. */
    static @Nullable InetSocketAddress fromEnvironment(Map<String, String> env) {
        String value = env.get("HTTPS_PROXY");
        if (value == null || value.isBlank()) {
            value = env.get("https_proxy");
        }
        if (value == null || value.isBlank()) {
            return null;
        }
        String spec = value.strip();
        try {
            URI uri = URI.create(spec.contains("://") ? spec : "http://" + spec);
            if (uri.getHost() == null) {
                return null;
            }
            int port = uri.getPort() > 0 ? uri.getPort() : ("https".equals(uri.getScheme()) ? 443 : 80);
            return InetSocketAddress.createUnresolved(uri.getHost(), port);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
