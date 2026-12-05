package com.editora.ui;

import com.editora.ai.AiProvider;

/** Test access to {@link AiCoordinator#explanationProvenance} from other packages. */
public final class AiProvenanceProbe {

    private AiProvenanceProbe() {}

    public static String provenance(AiProvider provider, String model) {
        return AiCoordinator.explanationProvenance(provider, model);
    }
}
