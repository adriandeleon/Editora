package com.editora.ui;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.util.Duration;

import com.editora.i18n.Messages;
import com.editora.testkit.Await;
import com.editora.tray.TrayView;
import com.editora.tray.Trays;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Settings' "Test the tray icon" (docs/ade-tray.md, "Testing the icon") with a fake tray: the test icon has a waiting
 * badge and a Remove item; the row says the icon is up, that none came and why, or that the tray did not answer; the
 * icon goes at Remove or when its time is up, and the Test button is back then.
 */
@Tag("fx")
class TrayProbeFxTest {

    private final AdeTrayFxTest.FakeTray tray = new AdeTrayFxTest.FakeTray();
    private final List<String> said = new CopyOnWriteArrayList<>();
    private final AtomicInteger ended = new AtomicInteger();
    private final Duration shownFor = TrayProbe.shownFor;
    private @Nullable SettingsRig rig;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
        Messages.init("en");
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeTray.factory = Trays::create;
            TrayProbe.shownFor = shownFor;
        });
        SettingsRig r = rig;
        if (r != null) {
            r.close();
        }
    }

    private TrayProbe start() throws Exception {
        return FxTestSupport.callOnFx(() -> {
            AdeTray.factory = tray::make;
            TrayProbe probe = new TrayProbe(said::add, ended::incrementAndGet);
            probe.start();
            return probe;
        });
    }

    private static boolean onFx(java.util.concurrent.Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    @Test
    void theTestIconWaitsWithABadgeAndGoesAtRemove() {
        TrayView view = TrayProbe.view();
        assertEquals(TrayView.State.WAITING, view.state());
        assertEquals(1, view.waiting(), "a badge of one: the look that asks for you");
        assertEquals(TrayProbe.REMOVE, view.items().getLast().id());
        assertTrue(view.items().getLast().enabled());
    }

    @Test
    void anIconThatComesIsSaidAndRemoveTakesItAway() throws Exception {
        TrayProbe probe = start();
        Await.until(() -> said.size() == 2, "the tray answered");
        assertEquals(List.of(tr("settings.adeTrayTest.asking"), tr("settings.adeTrayTest.shown")), said);
        assertEquals(TrayProbe.view(), tray.views.getLast(), "the test icon was shown");
        assertFalse(tray.disposed, "it stays for its ten seconds");

        tray.events().chosen(TrayProbe.REMOVE);
        Await.until(() -> onFx(probe::over), "Remove takes it away");
        assertTrue(tray.disposed);
        assertEquals(1, ended.get());
    }

    @Test
    void noIconIsSaidWithTheReasonAndTheTestEnds() throws Exception {
        tray.noIconBecause = "no StatusNotifierWatcher on the session bus";
        TrayProbe probe = start();
        Await.until(() -> onFx(probe::over), "the test ends with the answer");
        assertEquals(tr("settings.adeTrayTest.none", "no StatusNotifierWatcher on the session bus"), said.getLast());
        assertTrue(tray.disposed);
        assertEquals(1, ended.get());
    }

    @Test
    void aTrayThatNeverAnswersIsSaidAndTheIconGoesWhenTheTimeIsUp() throws Exception {
        FxTestSupport.runOnFx(() -> TrayProbe.shownFor = Duration.millis(150));
        TrayProbe probe = FxTestSupport.callOnFx(() -> {
            AdeTray.factory = e -> tray; // made, but the desktop never says whether it shows it
            TrayProbe p = new TrayProbe(said::add, ended::incrementAndGet);
            p.start();
            return p;
        });
        Await.until(() -> onFx(probe::over), "the time ran out");
        assertEquals(tr("settings.adeTrayTest.noAnswer"), said.getLast());
        assertTrue(tray.disposed);
    }

    @Test
    void aShownIconGoesWhenItsTimeIsUpAndTheAnswerStays() throws Exception {
        FxTestSupport.runOnFx(() -> TrayProbe.shownFor = Duration.millis(150));
        TrayProbe probe = start();
        Await.until(() -> onFx(probe::over), "the time ran out");
        assertEquals(tr("settings.adeTrayTest.shown"), said.getLast(), "what the desktop answered is still said");
        assertTrue(tray.disposed);
        assertEquals(1, ended.get());
    }

    @Test
    void theSettingsRowsTestButtonRunsATestAndWaitsForIt() throws Exception {
        SettingsRig r = SettingsRig.create();
        rig = r;
        FxTestSupport.runOnFx(r::show);
        Button test = FxTestSupport.callOnFx(() -> {
            SettingsAiPages pages = FxTestSupport.field(r.window, "aiPages");
            return FxTestSupport.field(pages, "trayTestButton");
        });
        Label note = FxTestSupport.callOnFx(() -> {
            SettingsAiPages pages = FxTestSupport.field(r.window, "aiPages");
            return FxTestSupport.field(pages, "trayTestNote");
        });
        FxTestSupport.runOnFx(() -> {
            AdeTray.factory = tray::make;
            test.fire();
            assertTrue(test.isDisabled(), "one test at a time");
        });
        Await.until(
                () -> onFx(() -> tr("settings.adeTrayTest.shown").equals(note.getText())),
                "the row says the icon came");
        tray.events().chosen(TrayProbe.REMOVE);
        Await.until(() -> onFx(() -> !test.isDisabled()), "the button is back once the icon is gone");
        assertTrue(tray.disposed);
    }
}
