package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.github.Forge;
import com.editora.i18n.Messages;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Every text the GitHub integration's shared classes look up has a GitLab twin in the catalog, so a GitLab window never
 * says "GitHub", "gh" or "pull request". The classes look keys up in their forge's words ({@code Forge.tr}); a key
 * written as GitHub's resolves to its {@code gitlab} counterpart. A key that names neither the forge nor its client
 * is shared ("Title", "Refresh").
 */
@Tag("guard")
class ForgeCatalogTest {

    /** The classes whose user-facing text is looked up in their forge's words. */
    private static final List<String> FORGE_AWARE = List.of(
            "GitHubCoordinator", "GitHubPanel", "PrReviewPane", "PrInlineReview", "ChecksListCard", "GitHubOpsHost");

    private static final Pattern KEY = Pattern.compile("\"([a-zA-Z][\\w]*(?:\\.[\\w]+)+)\"");

    /** What a text must not say in a GitLab window. */
    private static final Pattern GITHUB_WORDS =
            Pattern.compile("GitHub|\\bgh\\b|[Pp]ull [Rr]equest|\\bPRs?\\b|[Ww]orkflow run");

    @Test
    void everyForgeAwareTextHasAGitlabTwin() throws IOException {
        Set<String> missing = new TreeSet<>();
        for (String cls : FORGE_AWARE) {
            String src = Files.readString(Path.of("src/main/java/com/editora/ui/" + cls + ".java"));
            Matcher m = KEY.matcher(src);
            while (m.find()) {
                String key = m.group(1);
                if (!Messages.has(key) || key.startsWith("gitlab.")) {
                    continue;
                }
                boolean namesTheForge = key.contains("github")
                        || GITHUB_WORDS.matcher(Messages.tr(key)).find();
                if (namesTheForge && !Messages.has(Forge.mappedKey(key))) {
                    missing.add(cls + ": " + key + " → " + Forge.mappedKey(key));
                }
            }
        }
        assertEquals(new TreeSet<>(), missing, "add the GitLab twin of each to every catalog");
    }

    @Test
    void noGitlabTextNamesGithub() {
        List<String> wrong = new ArrayList<>();
        for (String key : List.of(
                "status.gitlab.ghNotFound",
                "status.gitlab.notAuthenticated",
                "status.gitlab.hostRejected",
                "status.gitlab.tokenRejected",
                "gitlab.panel.prs",
                "gitlab.panel.runs",
                "command.gitlab.checkoutPr",
                "command.gitlab.showRuns",
                "settings.gitlab.hint")) {
            String text = Messages.tr(key);
            if (GITHUB_WORDS.matcher(text).find()) {
                wrong.add(key + " = " + text);
            }
        }
        assertEquals(List.of(), wrong);
    }

    /**
     * Regression (GIT-7): GitLab writes a merge request's number {@code !12} ({@code #12} is an issue). Every GitLab
     * text, in every catalog, names a merge request that way. A {@code #} after a digit is a choice format's, not a
     * number's.
     */
    @Test
    void gitlabTextsWriteAMergeRequestsNumberWithABang() throws IOException {
        Pattern hashNumber = Pattern.compile("(?<![0-9<])#\\{");
        List<String> wrong = new ArrayList<>();
        try (var catalogs = Files.list(Path.of("src/main/resources/com/editora/i18n"))) {
            for (Path catalog : catalogs.sorted().toList()) {
                if (!catalog.getFileName().toString().startsWith("messages")) {
                    continue;
                }
                for (String line : Files.readAllLines(catalog)) {
                    int eq = line.indexOf('=');
                    if (eq > 0
                            && (line.startsWith("gitlab.") || line.startsWith("status.gitlab."))
                            && hashNumber.matcher(line.substring(eq + 1)).find()) {
                        wrong.add(catalog.getFileName() + ": " + line);
                    }
                }
            }
        }
        assertEquals(List.of(), wrong);
    }
}
