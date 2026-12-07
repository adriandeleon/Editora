package com.editora.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Spring Initializr New Spring Boot Project uses: start.spring.io unless another is set (a company's own),
 * stored blank while it is the default, and only an https address (or http to this computer) taken, since the
 * project it sends is opened and its build wrapper run.
 */
class SpringInitializrUrlSettingTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void startSpringIoUnlessAnotherIsSet() {
        Settings s = new Settings();
        assertEquals(Settings.DEFAULT_SPRING_INITIALIZR, s.getSpringInitializrUrl());
        assertEquals("", s.getSpringInitializrUrlRaw());

        s.setSpringInitializrUrl("  https://start.acme.example/initializr/ ");
        assertEquals("https://start.acme.example/initializr", s.getSpringInitializrUrl(), "no trailing slash");
        s.setSpringInitializrUrl("http://localhost:8080");
        assertEquals("http://localhost:8080", s.getSpringInitializrUrl(), "one run on this computer");

        s.setSpringInitializrUrl("https://start.spring.io/");
        assertEquals("", s.getSpringInitializrUrlRaw(), "the default is stored as blank, so it follows a move");
        s.setSpringInitializrUrl("https://start.acme.example");
        s.setSpringInitializrUrl("  ");
        assertEquals(Settings.DEFAULT_SPRING_INITIALIZR, s.getSpringInitializrUrl());
    }

    @Test
    void anAddressThatCouldServeSomeoneElsesProjectIsRefused() {
        Settings s = new Settings();
        s.setSpringInitializrUrl("https://start.acme.example");
        for (String bad : new String[] {
            "http://start.acme.example", // in the clear: anyone on the way could swap the project
            "ftp://start.acme.example",
            "start.acme.example",
            "https://",
            "https://start.acme.example/?x=1",
            "https://start.acme.example/#top",
            "https://bad host"
        }) {
            assertFalse(Settings.isAcceptableInitializrUrl(bad), bad);
            s.setSpringInitializrUrl(bad);
            assertEquals("https://start.acme.example", s.getSpringInitializrUrl(), bad + " leaves the one in use");
        }
        assertTrue(Settings.isAcceptableInitializrUrl(null));
        assertTrue(Settings.isAcceptableInitializrUrl("http://127.0.0.1:8080"));
        assertTrue(Settings.isAcceptableInitializrUrl("http://[::1]:8080"));
    }

    @Test
    void itIsSavedAndReadBack() throws Exception {
        Settings s = new Settings();
        s.setSpringInitializrUrl("https://start.acme.example");
        JsonNode saved = JSON.valueToTree(s);
        assertEquals(
                "https://start.acme.example", saved.get("springInitializrUrl").asText());
        assertFalse(saved.has("springInitializrUrlRaw"));
        Settings read = JSON.treeToValue(saved, Settings.class);
        assertEquals("https://start.acme.example", read.getSpringInitializrUrl());
        assertEquals(
                "", JSON.valueToTree(new Settings()).get("springInitializrUrl").asText());
    }
}
