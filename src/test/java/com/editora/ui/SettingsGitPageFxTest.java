package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.Callable;

import javafx.event.ActionEvent;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import javafx.stage.Stage;

import com.editora.git.GitService;
import com.editora.i18n.Messages;
import com.editora.testkit.Await;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Settings → Git in a real window: a wrong command path, and the rows that need Git switched on. */
@Tag("fx")
class SettingsGitPageFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
        Messages.init("en");
    }

    /**
     * A mistyped git path said "install git" and locked the Enable Git switch in the On position; now the pill
     * names the path, and the switch can still be turned off.
     */
    @Test
    void aWrongGitPathIsNamedAndTheSwitchStaysUsable() throws Exception {
        try (var fx = FxWindowFixture.create()) {
            SettingsWindow w = fx.controller.settingsWindow;
            FxTestSupport.runOnFx(() -> w.show(FxTestSupport.<Stage>field(fx.controller, "stage")));
            TextField path = SettingsRig.control(w, "gitPathField");
            Label status = SettingsRig.control(w, "gitStatusLabel");
            try {
                FxTestSupport.runOnFx(() -> {
                    path.setText("/nonexistent/editora-test/git");
                    path.fireEvent(new ActionEvent());
                });
                String expected = tr("settings.git.notFoundAt", "/nonexistent/editora-test/git");
                Await.until(() -> expected.equals(onFx(status::getText)), "the status " + expected);
                assertEquals(expected, FxTestSupport.callOnFx(status::getText));
                CheckBox git = SettingsRig.control(w, "gitCheck");
                assertFalse(git.isDisabled(), "the switch can still be turned off");
            } finally {
                // Committed, not only typed: the git command is app-wide (GitService.GIT_CMD), and a bad one left
                // behind made every later git test in this JVM fail (AdePrServicesFxTest, 2026-12-09).
                FxTestSupport.runOnFx(() -> {
                    path.setText("");
                    path.fireEvent(new ActionEvent());
                });
            }
            assertTrue(
                    GitService.runBackground(Path.of("."), false, "--version").ok(),
                    "the real git is back for the tests that run after this one");
        }
    }

    /** Blame, pull mode and auto-fetch used to stay live with Git off; only blame was greyed. */
    @Test
    void theRowsThatNeedGitGreyOutWhileItIsOff() throws Exception {
        try (var fx = FxWindowFixture.create()) {
            SettingsWindow w = fx.controller.settingsWindow;
            FxTestSupport.runOnFx(() -> {
                w.show(FxTestSupport.<Stage>field(fx.controller, "stage"));
                CheckBox git = SettingsRig.control(w, "gitCheck");
                ComboBox<?> pull = SettingsRig.control(w, "gitPullModeCombo");
                Map<?, Region> pages = FxTestSupport.field(w, "pages");
                Region page = pages.entrySet().stream()
                        .filter(e -> e.getKey().toString().equals("GIT"))
                        .findFirst()
                        .orElseThrow()
                        .getValue();
                // The page's switches, in order: Enable Git, blame, review comments in the project, fetch
                // automatically.
                var switches = SettingsRemoteSitesFxTest.all(page, SettingSwitch.class, new ArrayList<>());
                assertEquals(4, switches.size());
                Spinner<?> minutes = SettingsRig.control(w, "gitAutoFetchSpinner");
                git.setSelected(true);
                assertFalse(pull.isDisabled(), "pull mode on");
                assertFalse(
                        switches.get(1).isDisabled()
                                || switches.get(2).isDisabled()
                                || switches.get(3).isDisabled(),
                        "blame, review comments, fetch on");
                git.setSelected(false);
                assertTrue(pull.isDisabled(), "pull mode");
                assertTrue(switches.get(1).isDisabled(), "blame");
                assertTrue(switches.get(2).isDisabled(), "review comments in the project");
                assertTrue(switches.get(3).isDisabled(), "fetch automatically");
                assertTrue(minutes.isDisabled(), "minutes");
                assertFalse(switches.get(0).isDisabled(), "Enable Git itself");
                assertFalse(SettingsRig.<TextField>control(w, "gitPathField").isDisabled(), "the path stays editable");
                git.setSelected(true);
            });
        }
    }

    /** {@code probe}'s answer, read on the FX thread, for a condition {@link Await} checks. */
    private static <T> T onFx(Callable<T> probe) {
        try {
            return FxTestSupport.callOnFx(probe);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
