package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.editora.io.PathKeys;
import com.editora.objective.Objective;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE window's side of Hybrid (C12, docs/design/ade/objectives.md): the objective strip in each IDE window that
 * shows one, on the folder the objective's lead works in. It shows windows and the strip in them; agents, tabs,
 * terminals and projects stay as they are. A strip goes with the ADE window, whose agents it steers, when its window
 * turns to another folder, and when the developer closes it. FX thread.
 */
final class AdeHybrid {

    private final WindowManager windows;
    private final AdeObjectives objectives;

    /** Each IDE window in Hybrid: the objective its strip shows, by id, and the strip. */
    private final Map<MainController, Shown> strips = new HashMap<>();

    private record Shown(String objectiveId, AdeHybridStrip strip) {}

    /** The IDE window that asked for Hybrid before the objectives were read; null for none. */
    private @Nullable MainController asked;

    private boolean disposed;

    AdeHybrid(WindowManager windows, AdeObjectives objectives) {
        this.windows = windows;
        this.objectives = objectives;
    }

    /** Shows the IDE window on the folder {@code o}'s lead works in, opened when none is, with {@code o}'s strip. */
    void open(Objective o) {
        objectives
                .takeOver()
                .inFolder(
                        o,
                        folder -> windows.inIdeOn(folder, mc -> {
                            if (!disposed) {
                                show(mc, o.id());
                            }
                        }));
    }

    /**
     * {@code mc}'s window asks for Hybrid: the strip of the objective that works in its folder. Asked before the
     * objectives were read (the ADE window just opened), it comes once they are. Says so when there is none.
     */
    void askedIn(MainController mc) {
        if (!objectives.firstLookDone()) {
            asked = mc;
            return;
        }
        asked = null;
        Objective o = in(mc.windowProjectRoot());
        if (o == null) {
            mc.setStatus(tr("ade.hybrid.none"));
            return;
        }
        windows.focusWindowOf(mc); // the ADE opened over it
        show(mc, o.id());
    }

    /** The open objective whose lead works in {@code folder}, the one changed last when several do; null for none. */
    private @Nullable Objective in(@Nullable Path folder) {
        Objective found = null;
        if (folder == null) {
            return null;
        }
        for (Objective o : objectives.openObjectives()) {
            if (samePlace(o, folder) && (found == null || o.updatedAt() > found.updatedAt())) {
                found = o;
            }
        }
        return found;
    }

    private boolean samePlace(Objective o, Path folder) {
        Path at = objectives.takeOver().folder(o);
        return at != null
                && PathKeys.samePath(
                        at.toAbsolutePath().normalize(), folder.toAbsolutePath().normalize());
    }

    private void show(MainController mc, String id) {
        WindowPerspective perspective = mc.perspective();
        Objective o = objectives.find(id);
        if (perspective == null || o == null) {
            return;
        }
        Path root = mc.windowProjectRoot();
        if (root == null || !samePlace(o, root)) { // projects are switched off: the window is on no folder
            mc.setStatus(tr("ade.hybrid.none"));
            return;
        }
        Shown have = strips.get(mc);
        if (have == null || !have.objectiveId().equals(id)) {
            AdeHybridStrip strip = new AdeHybridStrip(actions(mc));
            fill(strip, o);
            perspective.show(strip, () -> strips.computeIfPresent(mc, (k, s) -> s.strip() == strip ? null : s));
            strips.put(mc, new Shown(id, strip));
        }
        Shown now = strips.get(mc);
        if (now != null) {
            now.strip().enter();
        }
    }

    private void fill(AdeHybridStrip strip, Objective o) {
        Path folder = objectives.takeOver().folder(o);
        strip.show(o, objectives.takeOver().placeOf(o), folder == null ? "" : folder.toString());
    }

    /** An objective, a session or an IDE window changed: each strip follows, and one out of place goes. */
    void changed() {
        if (disposed) {
            return;
        }
        MainController waiting = asked;
        if (waiting != null && objectives.firstLookDone()) {
            if (windows.liveControllers().contains(waiting)) {
                askedIn(waiting);
            }
            asked = null;
        }
        List<MainController> live = windows.liveControllers();
        for (Map.Entry<MainController, Shown> e : new ArrayList<>(strips.entrySet())) {
            MainController mc = e.getKey();
            Objective o = objectives.find(e.getValue().objectiveId());
            Path root = live.contains(mc) ? mc.windowProjectRoot() : null;
            if (o == null || root == null || !samePlace(o, root)) {
                close(mc);
            } else {
                fill(e.getValue().strip(), o);
            }
        }
    }

    private void close(MainController mc) {
        strips.remove(mc);
        WindowPerspective perspective = mc.perspective();
        if (perspective != null) {
            perspective.hide();
        }
    }

    /** The ADE window closes: every strip goes. */
    void dispose() {
        disposed = true;
        asked = null;
        new ArrayList<>(strips.keySet()).forEach(this::close);
    }

    private AdeHybridStrip.Actions actions(MainController mc) {
        return new AdeHybridStrip.Actions() {
            @Override
            public void takeOver(Objective o) {
                objectives.takeOver().take(o);
            }

            @Override
            public void resume(Objective o) {
                objectives.resume(o);
            }

            @Override
            public void showChanges(Objective o) {
                showInAdeAt(o, AdeObjectives.Focus.OVERVIEW, "");
                objectives.takeOver().showChanges(o);
            }

            @Override
            public boolean steer(Objective o, String text) {
                return objectives.steer(o, text);
            }

            @Override
            public void showInAde(Objective o) {
                String decision = o.holdingDecisions().isEmpty()
                        ? ""
                        : o.holdingDecisions().getFirst().id();
                showInAdeAt(
                        o, decision.isEmpty() ? AdeObjectives.Focus.OVERVIEW : AdeObjectives.Focus.DECISION, decision);
            }

            @Override
            public void close() {
                AdeHybrid.this.close(mc);
            }
        };
    }

    private void showInAdeAt(Objective o, AdeObjectives.Focus focus, String decision) {
        windows.openAde(null);
        objectives.open(o.id(), focus, decision);
    }

    /** Says {@code text} in the window of each strip that shows {@code o}: where its button was pressed. */
    void say(Objective o, String text) {
        strips.forEach((mc, shown) -> {
            if (shown.objectiveId().equals(o.id())) {
                mc.setStatus(text);
            }
        });
    }

    /** The strip {@code mc}'s window shows, or null (tests). */
    @Nullable
    AdeHybridStrip strip(MainController mc) {
        Shown s = strips.get(mc);
        return s == null ? null : s.strip();
    }
}
