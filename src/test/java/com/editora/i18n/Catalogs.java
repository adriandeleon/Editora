package com.editora.i18n;

import java.util.List;

/** The bundled catalogs as tests name them, from {@link Messages#available}: a new language needs no test edits. */
public final class Catalogs {

    /** Language codes with the English base as {@code ""}: {@code "", "it", "es", …}. */
    public static final List<String> CODES_WITH_BASE_EMPTY = Messages.available().keySet().stream()
            .map(code -> "en".equals(code) ? "" : code)
            .toList();

    /** Resource-name suffixes: {@code ""} for the English base, then {@code "_it"}, {@code "_es"}, …. */
    public static final List<String> SUFFIXES = CODES_WITH_BASE_EMPTY.stream()
            .map(code -> code.isEmpty() ? "" : "_" + code)
            .toList();

    private Catalogs() {}
}
