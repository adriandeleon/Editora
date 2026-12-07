package com.editora.harness;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecretRedactorTest {

    private final SecretRedactor redactor = new SecretRedactor(List.of());

    private String hide(String text) {
        return redactor.redact(text).text();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "AKIAIOSFODNN7EXAMPLQ",
                "ghp_" + "a1B2c3D4e5F6g7H8i9J0k1L2m3N4o5P6q7R8",
                "github_pat_11ABCDEFG0123456789_abcdefghijklmnopqrstuvwxyz",
                "glpat-abcdefghij1234567890",
                "sk-ant-api03-abcdefghijklmnopqrstuvwxyz012345",
                "sk-proj-abcdefghijklmnopqrstuvwxyz0123456789",
                "sk-4f2b9c1d8e7a6b5c4d3e2f1a0b9c8d7e",
                "xoxb-1234567890-abcdefghijkl",
                "AIzaSyA1b2C3d4E5f6G7h8I9j0K1l2M3n4O5p6Q",
                "sk_live_51H8abcdefghijklmnop",
                "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.dozjgNryP4J3jVmNHl0w5N_XgL0n3I9PlFUP0THsR8U"
            })
    void wellKnownTokensAreHidden(String token) {
        String out = hide("token in a log line: " + token + " (end)");
        assertFalse(out.contains(token), out);
        assertTrue(out.contains(SecretRedactor.MARK), out);
        assertTrue(out.endsWith("(end)"), "the text around it stays: " + out);
    }

    @Test
    void aPrivateKeyBlockIsHiddenWhole() {
        String key = "-----BEGIN OPENSSH PRIVATE KEY-----\nb3BlbnNzaC1rZXktdjEAAAAABG5vbmUAAAAEbm9u\nZQAAAA\n"
                + "-----END OPENSSH PRIVATE KEY-----";
        String out = hide("before\n" + key + "\nafter");
        assertEquals("before\n[REDACTED:private-key]\nafter", out);
    }

    @Test
    void assignmentsOfSecretsInConfigFilesAreHiddenNotTheirNames() {
        String env = """
                DATABASE_URL=postgres://app:s3cretPassw0rd@db:5432/app
                STRIPE_SECRET=whsec_9f8e7d6c5b4a
                API_KEY="Zm9vYmFyYmF6cXV4MTIz"
                export GITHUB_TOKEN=abc123def456ghi789
                PORT=8080
                DEBUG=true
                """;
        String out = hide(env);
        assertFalse(out.contains("s3cretPassw0rd"), out);
        assertTrue(out.contains("postgres://app:[REDACTED:password]@db:5432/app"), out);
        assertTrue(out.contains("STRIPE_SECRET=[REDACTED:secret]"), out);
        assertTrue(out.contains("API_KEY=\"[REDACTED:secret]\""), out);
        assertTrue(out.contains("export GITHUB_TOKEN=[REDACTED:secret]"), out);
        assertTrue(out.contains("PORT=8080") && out.contains("DEBUG=true"), "the rest is untouched: " + out);

        String json = "{\"client_secret\": \"8fK2mQ9xL4pR7tW1\", \"name\": \"shop\"}";
        assertEquals("{\"client_secret\": \"[REDACTED:secret]\", \"name\": \"shop\"}", hide(json));
        assertEquals("password: [REDACTED:secret]", hide("password: hunter2hunter2"));
        assertTrue(hide("db.password=Tr0ub4dor&3x").contains("[REDACTED:secret]"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "String token = request.getHeader(\"Authorization\");",
                "apiKey = process.env.OPENAI_API_KEY",
                "password = settings.password",
                "API_KEY=${API_KEY}",
                "API_KEY=<your-api-key>",
                "SECRET=changeme123",
                "token: your_token_here",
                "password=********",
                "TOKEN=xxxxxxxxxxxx",
                "private static final String TOKEN_HEADER = \"X-Token\";",
                "if (password.equals(other)) {",
                "tokens = tokenize(line)",
                "auth_required = true"
            })
    void codeAndPlaceholdersAreLeftAlone(String line) {
        assertEquals(line, hide(line));
    }

    @Test
    void knownKeysAndSecretEnvironmentValuesAreHiddenWherever() {
        SecretRedactor r = SecretRedactor.of(
                List.of("my-deepseek-key-123456", "short"),
                Map.of("SERVICE_TOKEN", "opaque.value.1234", "HOME", "/home/dev", "PATH", "/usr/bin"));
        SecretRedactor.Result out =
                r.redact("key my-deepseek-key-123456 twice my-deepseek-key-123456; env opaque.value.1234; /home/dev");
        assertEquals(
                "key [REDACTED:known-key] twice [REDACTED:known-key]; env [REDACTED:known-key]; /home/dev", out.text());
        assertEquals(3, out.hidden());
        assertEquals("short", r.redact("short").text(), "a value too short to match safely is left");
    }

    @Test
    void aPlaceholderIsNotHiddenAgainAndIsSpottedInWrites() {
        String once = hide("TOKEN=abc123def456ghi789");
        assertEquals(once, hide(once));
        assertTrue(SecretRedactor.hasPlaceholder(once));
        assertFalse(SecretRedactor.hasPlaceholder("TOKEN=abc"));
        assertTrue(SecretRedactor.note(2).contains("2 secret values were hidden"));
    }
}
