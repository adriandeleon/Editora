package com.editora.ui;

import javafx.stage.Stage;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A window that is not showing does not measure its toolbar for a zoom change (a whole CSS pass on its project combo),
 * and measures it as it shows again. A test fork's closed windows each did it on every zoom step, until they were
 * collected, and held the FX thread past an FX task's 20 s on macOS CI (SettingsRoundTripFxTest).
 */
@Tag("fx")
class WindowToolbarHiddenZoomFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void zoomBack() throws Exception {
        DefaultUiZoom.restore();
    }

    @Test
    void aHiddenWindowMeasuresItsToolbarAsItShowsAgain() throws Exception {
        FxWindowFixture fx = FxWindowFixture.create();
        try {
            Stage stage = FxTestSupport.field(fx.controller, "stage");
            FxTestSupport.runOnFx(() -> {
                if (!stage.isShowing()) {
                    stage.show();
                }
            });
            FxTestSupport.drainFx();
            Object toolbar = FxTestSupport.field(fx.controller, "toolbar");
            int before = FxTestSupport.callOnFx(() -> FxTestSupport.<Integer>field(toolbar, "measurements"));

            FxTestSupport.runOnFx(stage::hide);
            FxTestSupport.runOnFx(() -> Themes.applyUiZoom(150));
            FxTestSupport.drainFx();
            assertEquals(
                    before,
                    FxTestSupport.callOnFx(() -> FxTestSupport.<Integer>field(toolbar, "measurements")),
                    "not measured while its window does not show");

            FxTestSupport.runOnFx(stage::show);
            FxTestSupport.drainFx();
            FxTestSupport.drainFx();
            assertEquals(
                    before + 1,
                    FxTestSupport.callOnFx(() -> FxTestSupport.<Integer>field(toolbar, "measurements")),
                    "measured once, at the new zoom, as it shows again");
        } finally {
            fx.dispose();
        }
    }
}
