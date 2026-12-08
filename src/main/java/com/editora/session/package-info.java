/**
 * Agent sessions apart from any window: what a chat has shown ({@link com.editora.session.TranscriptModel}), so
 * more than one view (the IDE's AI Agent panel, the ADE window) can show the same chat and stay in step; and the
 * catalog of every chat ({@link com.editora.session.SessionCatalog}, one {@link com.editora.session.SessionRecord}
 * per chat) that the sessions sidebar and the Chats list read. Pure: no JavaFX here; the views live in
 * {@code com.editora.ui}.
 */
@NullMarked
package com.editora.session;

import org.jspecify.annotations.NullMarked;
