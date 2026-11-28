package com.editora.editor;

import javafx.scene.Node;

/** Test access to {@link CodeActionBulb}'s package-private checks. */
public final class CodeActionBulbTestHooks {

    private CodeActionBulbTestHooks() {}

    public static boolean onScreen(Node node) {
        return CodeActionBulb.onScreen(node);
    }
}
