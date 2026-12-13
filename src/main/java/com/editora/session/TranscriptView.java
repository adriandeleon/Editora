package com.editora.session;

/** Something that shows a {@link TranscriptModel}: the AI Agent panel, the ADE window's transcript, a test. */
@FunctionalInterface
public interface TranscriptView {

    /** Shows {@code event}. Called on the model's thread, in order. */
    void apply(TranscriptEvent event);
}
