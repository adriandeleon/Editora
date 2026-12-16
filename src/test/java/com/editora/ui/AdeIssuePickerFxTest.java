package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import javafx.event.Event;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.github.Forge;
import com.editora.github.IssueListParser;
import com.editora.github.IssueViewParser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Start from an issue's picker against a fake forge (round-2 idea 10): what it says with no forge, signed out, with
 * no network and with no open issues; how the filter narrows the list and Enter picks, reads {@code #N} or searches the
 * forge; and the chip it hands on, with the issue's text or, when the issue cannot be read, saying so. No network.
 */
@Tag("fx")
class AdeIssuePickerFxTest {

    private static final Path FOLDER = Path.of("/work/shop");

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static IssueListParser.Issue row(int n, String title, String... labels) {
        return new IssueListParser.Issue(n, title, "ada", "OPEN", List.of(labels), "", "https://x/issues/" + n);
    }

    private static IssueViewParser.IssueDetail detail(int n, String title, String body) {
        return new IssueViewParser.IssueDetail(n, title, body, "ada", "OPEN", List.of(), "https://x/issues/" + n);
    }

    @Test
    void noForgeSignedOutOrNoNetworkIsSaidInsteadOfAnEmptyList() throws Exception {
        FxTestSupport.runOnFx(() -> {
            FakePrHost host = new FakePrHost();
            host.where = new AdePr.Where(Forge.GITHUB, AdePr.Problem.NO_AUTH, "");
            AdeIssuePicker picker = new AdeIssuePicker(FOLDER, host, chip -> {});
            picker.load();
            assertEquals(AdePr.problemText(host.where), picker.status.getText());
            assertTrue(picker.status.isVisible());
            assertEquals(List.of("where"), host.calls, "no list asked of a forge that cannot answer");
            picker.filter.setText("#4");
            picker.enter();
            assertEquals(List.of("where"), host.calls, "nor a read");

            host.where = new AdePr.Where(null, AdePr.Problem.NO_FORGE, "");
            picker.load();
            assertEquals(AdePr.problemText(host.where), picker.status.getText());

            host.where = AdePr.Where.on(Forge.GITHUB);
            host.issuesError = "error connecting to api.github.com\ncheck your internet connection";
            picker.load();
            assertEquals(tr("ade.issue.listFailed", "error connecting to api.github.com"), picker.status.getText());
            host.issuesError = " ";
            picker.load();
            assertEquals(tr("ade.issue.listFailed", tr("ade.issue.noAnswer")), picker.status.getText());

            host.issuesError = null;
            picker.filter.clear();
            picker.load();
            assertEquals(tr("ade.start.issue.none", "GitHub"), picker.status.getText(), "none open: said");
            assertTrue(picker.list.getItems().isEmpty());
        });
    }

    @Test
    void theFilterNarrowsAndEnterPicksReadsOrSearches() throws Exception {
        FxTestSupport.runOnFx(() -> {
            FakePrHost host = new FakePrHost();
            host.issues = List.of(row(12, "Fix the cart total", "bug"), row(13, "Slow search", "perf"));
            host.details.put(13, detail(13, "Slow search", "It takes 9 s."));
            host.details.put(99, detail(99, "An old one", "Closed long ago."));
            List<AgentMention> picked = new ArrayList<>();
            AdeIssuePicker picker = new AdeIssuePicker(FOLDER, host, picked::add);
            picker.load();
            assertEquals(List.of("where", "issues github"), host.calls);
            assertEquals(2, picker.list.getItems().size());
            assertFalse(picker.status.isVisible(), "rows listed: nothing to say");
            assertEquals(
                    "#12 Fix the cart total  [bug]",
                    AdeIssuePicker.rowText(picker.list.getItems().getFirst()));

            picker.filter.setText("PERF");
            assertEquals(
                    List.of(13),
                    picker.list.getItems().stream()
                            .map(IssueListParser.Issue::number)
                            .toList());
            Event.fireEvent(picker.filter, key(KeyCode.ENTER));
            assertEquals("issue 13", host.calls.getLast(), "Enter reads the row chosen with its text");
            assertEquals(1, picked.size());
            assertEquals("#13 Slow search", picked.getFirst().label());
            assertTrue(
                    picked.getFirst().text().endsWith("It takes 9 s."),
                    picked.getFirst().text());

            picker.filter.setText("#99");
            assertTrue(picker.list.getItems().isEmpty());
            assertEquals(tr("ade.issue.enterReads", "#99", "GitHub"), picker.status.getText());
            picker.enter();
            assertEquals("issue 99", host.calls.getLast(), "a number not listed is read (a closed one too)");
            assertEquals("#99 An old one", picked.getLast().label());

            picker.filter.setText("#404");
            picker.enter();
            assertEquals(tr("ade.issue.readFailed", "#404", "HTTP 404: Not Found"), picker.status.getText());
            assertEquals(2, picked.size(), "an issue that cannot be read is not picked");

            picker.filter.setText("total");
            assertEquals(1, picker.list.getItems().size());
            picker.filter.setText("cents");
            assertEquals(tr("ade.issue.enterSearches", "GitHub"), picker.status.getText());
            picker.enter();
            assertEquals("issues github cents", host.calls.getLast(), "words not listed: the forge is searched");
            assertEquals(tr("ade.issue.searchNone", "cents", "GitHub"), picker.status.getText());
            host.issues = List.of(row(12, "Cart total is off by cents"));
            picker.enter();
            assertEquals(1, picker.list.getItems().size(), "a search's rows show as the forge found them");

            picker.filter.clear();
            host.issues = List.of(row(12, "Fix the cart total"));
            picker.load();
            picker.list.getSelectionModel().clearSelection();
            Event.fireEvent(picker.list, key(KeyCode.ENTER));
            assertEquals("issue 12", host.calls.getLast(), "Enter in the list: the first row when none is chosen");
            IssueViewParser.IssueDetail unread = new IssueViewParser.IssueDetail(
                    12,
                    "Fix the cart total",
                    tr("ade.issue.text.unread"),
                    "ada",
                    "OPEN",
                    List.of(),
                    "https://x/issues/12");
            assertEquals(AdeIssues.chip(unread), picked.getLast(), "unreadable: what the row knew, said so");
            assertFalse(picker.status.isVisible());
        });
    }

    @Test
    void aLateAnswerToAnEarlierCallIsDropped() throws Exception {
        FxTestSupport.runOnFx(() -> {
            List<Runnable> held = new ArrayList<>();
            FakePrHost slow = new FakePrHost() {
                @Override
                public void issues(
                        Path folder,
                        Forge forge,
                        com.editora.github.GitHubListQuery query,
                        java.util.function.Consumer<com.editora.github.GitHubService.IssueListResult> done) {
                    held.add(() -> super.issues(folder, forge, query, done));
                }
            };
            slow.issues = List.of(row(1, "First"));
            AdeIssuePicker picker = new AdeIssuePicker(FOLDER, slow, chip -> {});
            picker.load();
            picker.load();
            slow.issues = List.of(row(2, "Second"), row(3, "Third"));
            held.get(1).run();
            held.get(0).run(); // the first load's answer comes last: dropped
            assertEquals(
                    Set.of(2, 3),
                    Set.copyOf(picker.list.getItems().stream()
                            .map(IssueListParser.Issue::number)
                            .toList()));
        });
    }

    @Test
    void anIssuesChipCanBeEditedInPlace() throws Exception {
        FxTestSupport.runOnFx(() -> {
            int[] changed = {0};
            AgentPromptAssist assist = new AgentPromptAssist(new TextArea(), () -> changed[0]++);
            AgentMention chip = AdeIssues.chip(detail(12, "Fix the cart total", "Long text"));
            assist.addMention(chip);
            AgentMention shorter = AdeIssues.withText(chip, "Short");
            assist.replaceMention(chip, shorter);
            assertEquals(List.of(shorter), assist.mentions());
            assertEquals(2, changed[0]);
            assist.replaceMention(chip, shorter); // not there any more: nothing
            assertEquals(2, changed[0]);
            List<javafx.scene.Node> chips =
                    AgentPromptAssist.mentionChips(assist.mentions(), assist::removeMention, m -> {});
            assertEquals(1, chips.size());
            javafx.scene.Parent box = (javafx.scene.Parent) chips.getFirst();
            assertTrue(box.getStyleClass().contains("agent-chip-issue"));
            assertEquals(3, box.getChildrenUnmodifiable().size(), "its title, Edit, then ×");
            assertEquals(
                    2,
                    ((javafx.scene.Parent) AgentPromptAssist.mentionChips(assist.mentions(), m -> {})
                                    .getFirst())
                            .getChildrenUnmodifiable()
                            .size(),
                    "no edit handed in: no Edit");
        });
    }

    private static KeyEvent key(KeyCode code) {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false);
    }
}
