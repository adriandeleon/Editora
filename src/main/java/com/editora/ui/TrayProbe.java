package com.editora.ui;

import java.util.List;
import java.util.function.Consumer;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.util.Duration;

import com.editora.tray.Tray;
import com.editora.tray.TrayView;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Settings' "Test the tray icon" (docs/ade-tray.md, "Testing the icon"): a tray icon of its own, with a waiting badge,
 * for {@link #shownFor} or until its menu's Remove, whatever the ADE window does. What the desktop answered is said
 * through {@code say}: the icon is up, none came and why, or no answer in that time. The icon is made the way the
 * ADE's is ({@link AdeTray#factory}), so the answer is the one the ADE would get. FX thread.
 */
final class TrayProbe {

    /** The menu's ids: its title line and Remove. */
    static final int TITLE = 1;

    static final int REMOVE = 2;

    /** How long the test icon stays, and how long an answer is waited for. A test makes it shorter. */
    static Duration shownFor = Duration.seconds(10);

    private final Consumer<String> say;
    private final Runnable ended;
    private final PauseTransition timer = new PauseTransition();
    private @Nullable Tray tray;
    private boolean answered;
    private boolean over;

    /** A test that says what it finds through {@code say} and runs {@code ended} once its icon is gone. */
    TrayProbe(Consumer<String> say, Runnable ended) {
        this.say = say;
        this.ended = ended;
    }

    /** Shows the test icon. */
    void start() {
        say.accept(tr("settings.adeTrayTest.asking"));
        timer.setDuration(shownFor);
        timer.setOnFinished(e -> {
            if (!answered) {
                say.accept(tr("settings.adeTrayTest.noAnswer"));
            }
            end();
        });
        timer.play();
        Tray made = AdeTray.factory.apply(new Tray.Events() {
            @Override
            public void activated() {}

            @Override
            public void chosen(int id) {
                if (id == REMOVE) {
                    Platform.runLater(TrayProbe.this::end);
                }
            }

            @Override
            public void availability(boolean shown, String reason) {
                Platform.runLater(() -> answered(shown, reason));
            }
        });
        tray = made; // its answer comes through runLater, so not before this
        if (made != null) {
            made.show(view());
        }
    }

    /** Whether the test icon is gone. A test seam. */
    boolean over() {
        return over;
    }

    /** The test icon: waiting, with a badge of one, so its look is the one that asks for you. Pure but for the catalog. */
    static TrayView view() {
        String title = tr("ade.tray.test");
        return new TrayView(
                TrayView.State.WAITING,
                1,
                title,
                List.of(
                        TrayView.Item.note(TITLE, title),
                        TrayView.Item.divider(),
                        TrayView.Item.action(REMOVE, tr("ade.tray.testRemove"))));
    }

    private void answered(boolean shown, String reason) {
        if (over || answered) {
            return; // the first answer is the one said
        }
        answered = true;
        if (shown) {
            say.accept(tr("settings.adeTrayTest.shown"));
        } else {
            say.accept(tr("settings.adeTrayTest.none", reason));
            end();
        }
    }

    /** Removes the test icon, once. */
    void end() {
        if (over) {
            return;
        }
        over = true;
        timer.stop();
        Tray t = tray;
        tray = null;
        if (t != null) {
            t.dispose();
        }
        ended.run();
    }
}
