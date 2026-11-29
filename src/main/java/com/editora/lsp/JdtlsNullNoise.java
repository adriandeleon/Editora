package com.editora.lsp;

import java.util.List;

import org.eclipse.lsp4j.Diagnostic;
import org.jspecify.annotations.Nullable;

/**
 * Drops the one null-analysis report jdtls has no preference for: "Illegal redefinition of parameter X, inherited
 * method from Y does not constrain this parameter", for an override of an unannotated library method in a
 * {@code @NullMarked} package (JavaFX's {@code Application.start(Stage)}, a library listener). ECJ files it under
 * {@code nullSpecViolation}, the same switch as returning null from a {@code @NonNull} method, so it cannot be
 * turned off without that; NullAway and IntelliJ treat an unannotated supertype as unconstrained and say nothing.
 * The same problem against an annotated supertype ("…is declared as @Nullable") has its own code and stays.
 * The unchecked-conversion half of the noise is off through {@link LspServerSettings#NULL_NOISE_PREFS}.
 */
final class JdtlsNullNoise {

    /**
     * {@code IProblem.IllegalDefinitionToNonNullParameter}, as jdtls sends it in {@code Diagnostic.code}: the
     * "does not constrain this parameter" form, reported only when the inherited parameter has no annotation.
     * The annotated form, {@code IllegalRedefinitionToNonNullParameter} (67109779), is a real mistake and stays.
     */
    static final String ILLEGAL_DEFINITION_TO_NON_NULL_PARAMETER = "67109780";

    private JdtlsNullNoise() {}

    /** True for jdtls's server id. */
    static boolean isJdtls(@Nullable String serverId) {
        return "java".equals(serverId);
    }

    /** Removes the unconstrained-supertype redefinitions from {@code diagnostics}, in place. */
    static void drop(@Nullable List<Diagnostic> diagnostics) {
        if (diagnostics == null || diagnostics.isEmpty()) {
            return;
        }
        try {
            diagnostics.removeIf(JdtlsNullNoise::isNoise);
        } catch (UnsupportedOperationException e) {
            // an immutable list (never from LSP4J's reader): left as it is
        }
    }

    static boolean isNoise(Diagnostic d) {
        var code = d.getCode();
        String text = code == null ? null : code.isLeft() ? code.getLeft() : String.valueOf(code.getRight());
        return ILLEGAL_DEFINITION_TO_NON_NULL_PARAMETER.equals(text);
    }
}
