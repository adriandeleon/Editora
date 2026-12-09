package com.editora.process;

/**
 * What a tracked process is for, as the Activity view groups and names it. {@link #OTHER} is what a process
 * tracked without a {@link ProcessLabel} gets.
 */
public enum ProcessKind {
    LANGUAGE_SERVER,
    DEBUG_ADAPTER,
    TERMINAL,
    RUN,
    BUILD,
    AGENT,
    WATCHER,
    OTHER;

    /** Message-catalog key of the kind's short name ("activity.kind.languageServer"). */
    public String messageKey() {
        return switch (this) {
            case LANGUAGE_SERVER -> "activity.kind.languageServer";
            case DEBUG_ADAPTER -> "activity.kind.debugAdapter";
            case TERMINAL -> "activity.kind.terminal";
            case RUN -> "activity.kind.run";
            case BUILD -> "activity.kind.build";
            case AGENT -> "activity.kind.agent";
            case WATCHER -> "activity.kind.watcher";
            case OTHER -> "activity.kind.other";
        };
    }

    /**
     * Whether stopping it can lose the user's work — a shell, or a program they started — so the Activity view
     * asks first.
     */
    public boolean holdsUserWork() {
        return this == TERMINAL || this == RUN || this == BUILD || this == AGENT;
    }
}
