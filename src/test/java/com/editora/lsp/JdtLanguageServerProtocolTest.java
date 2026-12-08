package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import com.google.gson.JsonElement;
import org.eclipse.lsp4j.jsonrpc.json.MessageJsonHandler;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseMessage;
import org.eclipse.lsp4j.jsonrpc.services.ServiceEndpoints;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JdtLanguageServerProtocolTest {

    @Test
    void customResponseSurvivesTheProductionMethodRegistry() {
        String method = "java/checkToStringStatus";
        String wire = "{\"jsonrpc\":\"2.0\",\"id\":\"1\",\"result\":{\"fields\":[{\"name\":\"count\"}]}}";
        var handler = new MessageJsonHandler(ServiceEndpoints.getSupportedMethods(JdtLanguageServer.class));
        handler.setMethodProvider(id -> method);

        Object result = ((ResponseMessage) handler.parseMessage(wire)).getResult();

        assertNotNull(result);
        assertEquals(
                "count",
                ((JsonElement) result)
                        .getAsJsonObject()
                        .getAsJsonArray("fields")
                        .get(0)
                        .getAsJsonObject()
                        .get("name")
                        .getAsString());
    }

    @Test
    void jdtClientNotificationsAreRegistered() {
        var methods = ServiceEndpoints.getSupportedMethods(LanguageServerSession.class);

        assertTrue(methods.containsKey("language/status"));
        assertTrue(methods.containsKey("language/progressReport"));
        assertTrue(methods.containsKey("language/eventNotification"));
        assertTrue(methods.containsKey("language/actionableNotification"));
    }

    /** Go to Super Method's answer survives LSP4J: undeclared, it arrived as null. */
    @Test
    void findLinksAnswerSurvivesTheProductionMethodRegistry() {
        String wire = "{\"jsonrpc\":\"2.0\",\"id\":\"2\",\"result\":[{\"displayName\":\"demo.Shape.area\","
                + "\"kind\":\"method\",\"uri\":\"file:///p/Shape.java\",\"range\":{\"start\":{\"line\":3,"
                + "\"character\":27},\"end\":{\"line\":3,\"character\":31}}}]}";
        var handler = new MessageJsonHandler(ServiceEndpoints.getSupportedMethods(JdtLanguageServer.class));
        handler.setMethodProvider(id -> "java/findLinks");

        Object result = ((ResponseMessage) handler.parseMessage(wire)).getResult();

        assertNotNull(result, "the method must be declared on JdtLanguageServer");
        assertEquals(1, ((JsonElement) result).getAsJsonArray().size());
    }

    /**
     * The Spring Boot server's beans survive LSP4J (U12, Spring Boot review 2026-12-07): undeclared, the real server's
     * answer arrived as null, so the Map's Spring chip never showed and the {@code spring_*} tools found no beans.
     */
    @Test
    void springIndexBeansAnswerSurvivesTheProductionMethodRegistry() {
        String wire = "{\"jsonrpc\":\"2.0\",\"id\":3,\"result\":[{\"name\":\"greetingApplication\","
                + "\"type\":\"com.example.greeting.GreetingApplication\"}]}";
        var handler = new MessageJsonHandler(ServiceEndpoints.getSupportedMethods(JdtLanguageServer.class));
        handler.setMethodProvider(id -> SpringBootBeans.REQUEST);

        Object result = ((ResponseMessage) handler.parseMessage(wire)).getResult();

        assertNotNull(result, "the method must be declared on JdtLanguageServer");
        assertEquals(1, ((JsonElement) result).getAsJsonArray().size());
    }

    /**
     * Every {@code java/…} and {@code spring/…} request Editora sends is declared, or its answer is dropped to null.
     * Notifications, which have no answer, are listed apart.
     */
    @Test
    void everyJavaRequestEditoraSendsIsDeclared() throws Exception {
        Set<String> notifications = Set.of(
                "java/projectConfigurationUpdate",
                "java/projectConfigurationsUpdate",
                SpringBootBeans.UPDATED); // the server's, to Editora
        var declared =
                ServiceEndpoints.getSupportedMethods(JdtLanguageServer.class).keySet();
        Pattern literal = Pattern.compile("\"((?:java|spring)/[A-Za-z/]+)\"");
        List<String> missing = new ArrayList<>();
        try (var files = Files.walk(Path.of("src/main/java"))) {
            for (var file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                var m = literal.matcher(Files.readString(file));
                while (m.find()) {
                    if (!declared.contains(m.group(1)) && !notifications.contains(m.group(1))) {
                        missing.add(m.group(1) + " in " + file.getFileName());
                    }
                }
            }
        }
        assertTrue(missing.isEmpty(), "declare these on JdtLanguageServer: " + missing);
    }
}
