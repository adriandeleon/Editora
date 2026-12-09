package com.editora.i18n;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A packaged build formats dates and numbers in every UI language. The jlink image had no jdk.localedata, so java.base's
 * English data was all there was: German, Polish or Russian dates read "2026 Dec 8". The module now requires it and the
 * dist build trims it with {@code --include-locales}, which must name every bundled language.
 */
class LocaleDataInImageTest {

    private static final Pattern INCLUDE_LOCALES = Pattern.compile("--include-locales=([a-z,\\-*]+)");

    @Test
    void theModuleRequiresTheLocaleData() throws IOException {
        String moduleInfo = Files.readString(Path.of("src/main/java/module-info.java"));
        assertTrue(moduleInfo.contains("requires jdk.localedata;"), "module-info must require jdk.localedata");
    }

    @Test
    void theDistImageKeepsTheLocalesOfEveryUiLanguage() throws IOException {
        Matcher m = INCLUDE_LOCALES.matcher(Files.readString(Path.of("pom.xml")));
        assertTrue(m.find(), "pom.xml must trim jdk.localedata with --include-locales");
        List<String> kept = Arrays.asList(m.group(1).split(","));
        for (String code : Messages.available().keySet()) {
            assertTrue(kept.contains(code), "--include-locales in pom.xml is missing the UI language " + code);
        }
    }
}
