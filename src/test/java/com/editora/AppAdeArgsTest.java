package com.editora;

import java.nio.file.Path;
import java.util.List;

import com.editora.config.Settings;
import com.editora.ipc.SingleInstance;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code --ade} (docs/ade-launch.md): parsed and documented, which windows a launch opens for each "Start with"
 * value, and what a launch handed to the running editor carries and needs of it.
 */
class AppAdeArgsTest {

    private final Path cwd = Path.of("/work").toAbsolutePath();

    private static App.LaunchWindows ide() {
        return new App.LaunchWindows(true, false);
    }

    private static App.LaunchWindows ade() {
        return new App.LaunchWindows(false, true);
    }

    private static App.LaunchWindows both() {
        return new App.LaunchWindows(true, true);
    }

    @Test
    void theAdeFlagIsAnOptionOfEditorasOwnAndIsInTheHelp() {
        assertTrue(App.adeFlag(List.of("--ade")));
        assertTrue(App.adeFlag(List.of("--project", "p", "--ade")));
        assertFalse(App.adeFlag(List.of("README.md")));
        assertFalse(App.adeFlag(List.of("--", "--ade")), "after -- it is a file called --ade");
        assertNull(App.unknownOption(List.of("--ade", "--project=p")), "CLI-12: --ade is not refused");
        assertTrue(App.helpText().contains("--ade"), "CLI-01: --ade is in --help");
        assertTrue(App.fileTargets(List.of("--ade")).isEmpty(), "the flag is not a file to open");
    }

    @Test
    void harnessIsAnotherNameForTheAdeFlag() {
        assertTrue(App.adeFlag(List.of("--harness")), "C2, BLUEPRINT.md §1: --harness opens the ADE");
        assertTrue(App.adeFlag(List.of("--project", "p", "--harness")));
        assertFalse(App.adeFlag(List.of("--", "--harness")), "after -- it is a file called --harness");
        assertNull(App.unknownOption(List.of("--harness")), "not refused as an unknown option");
        assertTrue(App.helpText().contains("--harness"), "in --help");
        assertTrue(App.fileTargets(List.of("--harness")).isEmpty(), "the flag is not a file to open");
    }

    @Test
    void minimizedStartsTheAdeBehindItsIconAndIsHandedOnWithIt() {
        // docs/ade-tray.md, Pauta TRAY-05: what the start-at-login entry runs.
        assertTrue(App.minimizedFlag(List.of("--minimized")));
        assertTrue(App.adeFlag(List.of("--minimized")), "--minimized implies --ade: the icon is the ADE's");
        assertFalse(App.minimizedFlag(List.of("--", "--minimized")), "after -- it is a file");
        assertNull(App.unknownOption(List.of("--ade", "--minimized")), "CLI-12: --minimized is not refused");
        assertTrue(App.helpText().contains("--minimized"), "CLI-01: --minimized is in --help");
        for (String startWith : Settings.START_WITH_CHOICES) {
            assertEquals(ade(), App.launchWindows(List.of("--minimized"), startWith), startWith);
        }
        assertEquals(List.of("--ade", "--minimized"), App.forwardArgs(List.of("--minimized"), cwd));
        assertEquals(SingleInstance.Needs.ADE, App.forwardNeeds(List.of("--minimized"), false));
    }

    @Test
    void withoutTheFlagStartWithDecidesTheWindows() {
        List<String> bare = List.of();
        assertEquals(ide(), App.launchWindows(bare, Settings.START_WITH_IDE));
        assertEquals(ade(), App.launchWindows(bare, Settings.START_WITH_ADE));
        assertEquals(both(), App.launchWindows(bare, Settings.START_WITH_BOTH));
        List<String> project = List.of("--project=/work/alpha");
        assertEquals(ade(), App.launchWindows(project, Settings.START_WITH_ADE), "the ADE opens on the project");
    }

    @Test
    void theFlagOpensTheAdeWhateverStartWithSays() {
        for (String startWith : Settings.START_WITH_CHOICES) {
            assertEquals(ade(), App.launchWindows(List.of("--ade"), startWith), startWith);
            assertEquals(ade(), App.launchWindows(List.of("--ade", "--project", "p"), startWith), startWith);
        }
    }

    @Test
    void whatOnlyTheIdeShowsOpensTheIdeToo() {
        // Files, a new buffer, the agent layout: the IDE opens whatever "Start with" says, and --ade adds the ADE.
        assertEquals(ide(), App.launchWindows(List.of("a.txt"), Settings.START_WITH_IDE));
        assertEquals(both(), App.launchWindows(List.of("a.txt"), Settings.START_WITH_ADE));
        assertEquals(both(), App.launchWindows(List.of("--ade", "a.txt"), Settings.START_WITH_IDE));
        assertEquals(both(), App.launchWindows(List.of("--ade", "--new-file"), Settings.START_WITH_IDE));
        assertEquals(both(), App.launchWindows(List.of("--ade", "--agent"), Settings.START_WITH_IDE));
        // A window of its own, as asked: nothing beside it unless --ade asks.
        assertEquals(ide(), App.launchWindows(List.of("--diff-ui", "a", "b"), Settings.START_WITH_BOTH));
        assertEquals(ide(), App.launchWindows(List.of("--single-window"), Settings.START_WITH_ADE));
    }

    @Test
    void theAdeOpensOnTheProjectOptionMadeAbsolute() {
        assertEquals(
                Path.of("alpha").toAbsolutePath().normalize(), App.adeProject(List.of("--ade", "--project", "alpha")));
        assertNull(App.adeProject(List.of("--ade")));
    }

    @Test
    void aForwardedLaunchCarriesTheFlagAndAnAbsoluteProject() {
        List<String> out = App.forwardArgs(List.of("--ade", "--project", "alpha"), cwd, p -> false);
        assertTrue(out.contains("--ade"), out.toString());
        assertTrue(out.contains("--project=" + cwd.resolve("alpha").normalize()), out.toString());
        assertFalse(
                App.forwardArgs(List.of("--project", "alpha"), cwd, p -> false).contains("--ade"));
    }

    @Test
    void anAdeLaunchIsOnlyHandedToAnEditorThatOpensTheAde() {
        assertEquals(SingleInstance.Needs.ADE, App.forwardNeeds(List.of("--ade"), false));
        assertEquals(SingleInstance.Needs.ADE, App.forwardNeeds(List.of("--ade", "a.txt"), true));
        assertEquals(SingleInstance.Needs.NEW_WINDOWS, App.forwardNeeds(List.of("--new-file"), false));
        assertEquals(SingleInstance.Needs.FILES, App.forwardNeeds(List.of("a.txt"), true));
        assertEquals(SingleInstance.Needs.ANY, App.forwardNeeds(List.of(), false));
    }

    @Test
    void aForwardedAdeLaunchOpensTheIdeOnlyForWhatOnlyTheIdeShows() {
        assertFalse(App.explicitIdeRequest(List.of("--ade", "--project=/work/alpha")));
        assertTrue(App.explicitIdeRequest(List.of("--ade", "/work/a.txt")));
        assertTrue(App.explicitIdeRequest(List.of("--ade", "--prompt=go")));
    }
}
