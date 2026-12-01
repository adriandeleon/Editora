package com.editora.i18n;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The {@code .http} engine (the editora-http library) writes its errors and warnings from a catalog of its own, and the
 * UI reads some of them back in its own words ({@code ui/HttpFailureKind}, {@code ui/HttpEnvChoice}) or shows them
 * beside its own. So Editora keeps the engine's keys in its catalogs with the same text, and every UI language is
 * one the engine speaks: otherwise a German window would show an English "Connection refused".
 */
@Tag("guard")
class HttpEngineCatalogTest {

    private static Properties load(Class<?> owner, String resource) throws Exception {
        Properties p = new Properties();
        try (InputStream in = owner.getResourceAsStream(resource)) {
            assertTrue(in != null, "no " + resource);
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        return p;
    }

    private static String suffix(String lang) {
        return "en".equals(lang) ? "" : "_" + lang;
    }

    @Test
    void theEngineSpeaksEveryUiLanguage() {
        List<String> missing = new ArrayList<>(Messages.available().keySet());
        missing.removeAll(com.editora.http.support.Messages.available().keySet());
        assertEquals(
                List.of(),
                missing,
                "UI languages the editora-http library has no catalog for: add them to the library and vendor it again");
    }

    @Test
    void editorasCatalogsCarryTheEngineKeysWithTheEnginesText() throws Exception {
        List<String> wrong = new ArrayList<>();
        for (String lang : com.editora.http.support.Messages.available().keySet()) {
            Properties engine = load(
                    com.editora.http.support.Messages.class,
                    "/com/editora/http/i18n/messages" + suffix(lang) + ".properties");
            Properties ui = load(Messages.class, "/com/editora/i18n/messages" + suffix(lang) + ".properties");
            assertTrue(engine.size() > 100, lang + ": the engine's catalog looks empty");
            for (String key : engine.stringPropertyNames()) {
                if (!engine.getProperty(key).equals(ui.getProperty(key))) {
                    wrong.add(lang + ": " + key);
                }
            }
        }
        assertEquals(
                List.of(),
                wrong,
                "Editora's catalog differs from the engine's: change the text in both (the library's catalog is the "
                        + "one the engine writes from)");
    }
}
