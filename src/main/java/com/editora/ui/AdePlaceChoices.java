package com.editora.ui;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

import javafx.application.Platform;

import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

/**
 * The composers' "where the session runs" chips (G18; {@link AdePlaceChip}): each shows the chat its side shows while
 * that chat has had no first prompt, with its project's branches, read once per project off the FX thread and kept
 * for the window's life (a branch made since shows the next time the window opens; the New session dialog reads them
 * afresh). FX thread.
 */
final class AdePlaceChoices {

    private final Function<String, Optional<SessionRecord>> record;
    /** Each project's branches, as read; a project being read has none yet. */
    private final Map<Path, AdeWorktreeChoice.Branches> branches = new HashMap<>();

    private final Set<Path> reading = new HashSet<>();
    /** The composers showing a chat of a project being read: shown again once its branches are in. */
    private final Map<AdeComposer, AdeChat> waiting = new HashMap<>();

    AdePlaceChoices(Function<String, Optional<SessionRecord>> record) {
        this.record = record;
    }

    /** Shows where {@code chat} runs in {@code composer}'s chip; hidden for none, or once its first prompt went. */
    void show(AdeComposer composer, @Nullable AdeChat chat) {
        AdePlaceChip.Choice choice = chat == null ? null : chat.runsIn;
        Path project = chat == null || choice == null ? null : projectOf(chat);
        if (chat == null || choice == null || project == null) {
            waiting.remove(composer);
            composer.setPlace(null, AdeWorktreeChoice.Branches.NONE);
            return;
        }
        AdeWorktreeChoice.Branches known = branches.get(project);
        composer.setPlace(choice, known == null ? AdeWorktreeChoice.Branches.NONE : known);
        if (known == null) {
            waiting.put(composer, chat);
            read(project);
        } else {
            waiting.remove(composer);
        }
    }

    /** {@code chat} is now to run as {@code picked} (a pick on its composer's chip), shown in {@code composer}. */
    void picked(AdeComposer composer, @Nullable AdeChat chat, AdePlaceChip.Choice picked) {
        if (chat == null || chat.runsIn == null || chat.placing) {
            return; // its first prompt went meanwhile: where it runs moves only by Hand off now
        }
        chat.runsIn = picked;
        show(composer, chat);
    }

    /** The project folder of {@code chat}, as its record names it; null for none. */
    private @Nullable Path projectOf(AdeChat chat) {
        SessionRecord r = record.apply(chat.id).orElse(null);
        return r == null ? null : AdeProjects.pathOf(r.projectFolder());
    }

    /** Reads {@code project}'s branches off the FX thread, then shows them in the chips waiting for them. */
    private void read(Path project) {
        if (!reading.add(project)) {
            return;
        }
        Function<Path, AdeWorktreeChoice.Branches> how = AdeWorktreeChoice.readBranches;
        java.util.concurrent.CompletableFuture.supplyAsync(
                        () -> how.apply(project), com.editora.process.BlockingTasks.named("ade-place-branches"))
                .exceptionally(failure -> AdeWorktreeChoice.Branches.NONE)
                .thenAccept(found -> Platform.runLater(() -> {
                    reading.remove(project);
                    branches.put(project, found == null ? AdeWorktreeChoice.Branches.NONE : found);
                    for (Map.Entry<AdeComposer, AdeChat> e : Map.copyOf(waiting).entrySet()) {
                        if (project.equals(projectOf(e.getValue()))) {
                            show(e.getKey(), e.getValue());
                        }
                    }
                }));
    }
}
