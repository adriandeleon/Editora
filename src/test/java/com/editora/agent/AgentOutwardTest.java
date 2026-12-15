package com.editora.agent;

import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The outward gate's classes (H5 of docs/ade-harness-wants.md, D4): each class, chained commands split, a push of the
 * session's own branch told from a push of any other, and what stays local.
 */
class AgentOutwardTest {

    private static final String OWN = "editora/fix-login";

    @AfterEach
    void reset() {
        AgentOutward.clear();
    }

    private static AgentOutward.@org.jspecify.annotations.Nullable Kind kind(String command) {
        List<AgentOutward.Hit> hits = AgentOutward.classify(command, OWN);
        return hits.isEmpty() ? null : hits.getFirst().kind();
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                // pushes of the session's own branch
                "git push|OWN_PUSH",
                "git push origin|OWN_PUSH",
                "git push -u origin HEAD|OWN_PUSH",
                "git push --set-upstream origin editora/fix-login|OWN_PUSH",
                "git push origin HEAD:editora/fix-login|OWN_PUSH",
                "git push origin HEAD:refs/heads/editora/fix-login|OWN_PUSH",
                "git push --no-verify origin editora/fix-login:editora/fix-login|OWN_PUSH",
                // any other push
                "git push origin HEAD:main|PUSH",
                "git push origin main|PUSH",
                "git push origin HEAD:refs/heads/main|PUSH",
                "git push origin editora/fix-login main|PUSH",
                "git push --force|PUSH",
                "git push -f origin HEAD|PUSH",
                "git push origin +HEAD|PUSH",
                "git push origin :old-branch|PUSH",
                "git push origin --delete old-branch|PUSH",
                "git push --tags|PUSH",
                "git push --follow-tags|PUSH",
                "git push origin v1.2.0|PUSH",
                "git push --all|PUSH",
                "git push --mirror|PUSH",
                "git push https://example.com/other.git HEAD|PUSH",
                "git push ../elsewhere HEAD|PUSH",
                "git -C /some/other/repo push|PUSH",
                // forges
                "gh pr create --fill|FORGE",
                "gh pr merge 12 --squash|FORGE",
                "gh -R owner/repo pr comment 3 --body hi|FORGE",
                "gh issue create --title x|FORGE",
                "gh release create v1.0.0|FORGE",
                "gh release upload v1 a.zip|FORGE",
                "gh repo create foo --public|FORGE",
                "gh gist create notes.md|FORGE",
                "gh api -X POST repos/o/r/issues|FORGE",
                "gh api repos/o/r/issues -f title=x|FORGE",
                "gh workflow run deploy.yml|FORGE",
                "glab mr create --fill|FORGE",
                "glab mr merge 4|FORGE",
                "glab issue note 4 -m hi|FORGE",
                "glab release create v1|FORGE",
                // package publish
                "npm publish|PUBLISH",
                "pnpm -r publish --access public|PUBLISH",
                "yarn npm publish|PUBLISH",
                "bun publish|PUBLISH",
                "npm unpublish pkg@1.0.0|PUBLISH",
                "mvn clean deploy|PUBLISH",
                "./mvnw -B -DskipTests deploy|PUBLISH",
                "mvn release:perform|PUBLISH",
                "./gradlew publish|PUBLISH",
                "gradle :lib:publishAllPublicationsToSonatypeRepository|PUBLISH",
                "cargo publish|PUBLISH",
                "twine upload dist/*|PUBLISH",
                "python -m twine upload dist/*|PUBLISH",
                "poetry publish --build|PUBLISH",
                "uv publish|PUBLISH",
                "gem push foo-1.0.gem|PUBLISH",
                "dotnet nuget push pkg.nupkg|PUBLISH",
                "docker push ghcr.io/o/app:1|PUBLISH",
                "docker buildx build --push -t x .|PUBLISH",
                "npx changeset publish|PUBLISH",
                "goreleaser release --clean|PUBLISH",
                // deploys
                "vercel|DEPLOY",
                "vercel --prod|DEPLOY",
                "npx vercel deploy --prod|DEPLOY",
                "netlify deploy --prod|DEPLOY",
                "fly deploy|DEPLOY",
                "flyctl secrets set KEY=v|DEPLOY",
                "kubectl apply -f k8s/|DEPLOY",
                "kubectl -n prod rollout restart deploy/web|DEPLOY",
                "helm upgrade --install web ./chart|DEPLOY",
                "terraform apply -auto-approve|DEPLOY",
                "terraform -chdir=infra destroy|DEPLOY",
                "pulumi up --yes|DEPLOY",
                "firebase deploy --only hosting|DEPLOY",
                "npx wrangler pages deploy dist|DEPLOY",
                "aws s3 sync dist s3://bucket|DEPLOY",
                "gcloud run deploy web --source .|DEPLOY",
                "docker stack deploy -c stack.yml web|DEPLOY",
                // mail
                "git send-email --to=a@example.com 0001.patch|MAIL",
                "sendmail a@example.com < note.txt|MAIL",
                "mail -s hi a@example.com|MAIL",
                "curl --url smtps://smtp.example.com --mail-rcpt a@example.com -T m.txt|MAIL"
            })
    void eachClassIsNamed(String command, AgentOutward.Kind expected) {
        assertEquals(expected, kind(command), command);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "git status",
                "git commit -m 'npm publish; git push origin main'",
                "git commit -m \"deploy: fix; terraform apply later\"",
                "echo 'gh pr create'",
                "git push --dry-run origin main",
                "git push -n origin main",
                "git fetch origin && git log --oneline",
                "gh pr view 12",
                "gh pr list",
                "gh pr checks",
                "gh issue list",
                "gh api repos/o/r/pulls",
                "glab mr view 4",
                "npm install",
                "npm publish --dry-run",
                "mvn -q test",
                "mvn clean install -Dgoal=deploy",
                "./gradlew publishToMavenLocal",
                "cargo build --release",
                "docker build -t app .",
                "docker compose up -d",
                "kubectl get pods -n prod",
                "kubectl diff -f k8s/",
                "helm template ./chart",
                "terraform plan",
                "vercel dev",
                "vercel env pull",
                "netlify dev",
                "fly secrets list",
                "mail",
                "grep -rn 'git push' docs",
                "ls; pwd"
            })
    void localCommandsAreNotOutward(String command) {
        assertEquals(List.of(), AgentOutward.classify(command, OWN), command);
    }

    @Test
    void chainedCommandsAreSplitAndEachPartIsNamed() {
        List<AgentOutward.Hit> hits = AgentOutward.classify(
                "mvn -q test && git push -u origin HEAD; gh pr create --fill || npm publish | tee log", OWN);
        assertEquals(
                List.of(AgentOutward.Kind.OWN_PUSH, AgentOutward.Kind.FORGE, AgentOutward.Kind.PUBLISH),
                hits.stream().map(AgentOutward.Hit::kind).toList());
        assertEquals("gh pr create --fill", hits.get(1).part());

        assertEquals(AgentOutward.Kind.PUSH, kind("(cd ../other && git push origin HEAD:main)"));
        assertEquals(AgentOutward.Kind.FORGE, kind("x=$(gh release create v1)"));
        assertEquals(AgentOutward.Kind.FORGE, kind("echo \"$(gh pr merge 3)\""));
        assertEquals(AgentOutward.Kind.FORGE, kind("echo `gh pr merge 3`"));
        assertEquals(AgentOutward.Kind.PUBLISH, kind("bash -lc 'npm ci && npm publish'"));
        assertEquals(AgentOutward.Kind.PUBLISH, kind("bash -lc npm publish")); // an agent's report joined its argv
        assertEquals(AgentOutward.Kind.PUBLISH, kind("sh -c \"cargo publish\""));
        assertEquals(AgentOutward.Kind.DEPLOY, kind("make build & vercel --prod"));
        assertEquals(AgentOutward.Kind.DEPLOY, kind("CI=1 sudo -u deploy terraform apply"));
        assertEquals(AgentOutward.Kind.PUSH, kind("git commit -am wip\ngit push origin main"));
        assertEquals(AgentOutward.Kind.PUBLISH, kind("/usr/local/bin/npm publish"));
        // xargs adds the refs it reads: not known to be the session's own.
        assertEquals(AgentOutward.Kind.PUSH, kind("echo main | xargs git push origin"));
        // After a cd, a plain push may be another repository's: it asks.
        assertEquals(AgentOutward.Kind.PUSH, kind("cd ../other && git push"));
    }

    @Test
    void gitPushToMainIsCaughtAsAPushNotToTheSessionsOwnBranch() {
        AgentOutward.Hit hit = AgentOutward.firstAsked("git push origin HEAD:main", OWN, AgentOutward.DEFAULT_ALLOWED);
        assertNotNull(hit);
        assertEquals(AgentOutward.Kind.PUSH, hit.kind());
        assertEquals("git push origin HEAD:main", hit.part());
    }

    @Test
    void theSessionsOwnBranchIsAllowedByDefaultAndEverythingElseAsks() {
        assertNull(AgentOutward.firstAsked("git push -u origin HEAD", OWN, AgentOutward.DEFAULT_ALLOWED));
        assertNull(AgentOutward.firstAsked("git push", OWN, AgentOutward.DEFAULT_ALLOWED));
        // A chat with no branch of its own (it works in the project folder): every push asks.
        assertEquals(
                AgentOutward.Kind.PUSH,
                AgentOutward.firstAsked("git push", null, AgentOutward.DEFAULT_ALLOWED)
                        .kind());
        // The first part a class not allowed covers, past an allowed one.
        AgentOutward.Hit hit =
                AgentOutward.firstAsked("git push && gh pr create --fill", OWN, AgentOutward.DEFAULT_ALLOWED);
        assertNotNull(hit);
        assertEquals(AgentOutward.Kind.FORGE, hit.kind());
        // A project that allows pull requests: only the publish asks.
        EnumSet<AgentOutward.Kind> allowed = EnumSet.of(AgentOutward.Kind.OWN_PUSH, AgentOutward.Kind.FORGE);
        assertNull(AgentOutward.firstAsked("git push && gh pr create --fill", OWN, allowed));
        assertEquals(
                AgentOutward.Kind.PUBLISH,
                AgentOutward.firstAsked("gh pr create --fill && npm publish", OWN, allowed)
                        .kind());
    }

    @Test
    void aWatchedSessionAsksAndAnotherDoesNot() {
        assertNull(AgentOutward.asks("s1", "git push origin HEAD:main"), "not watched: no gate");
        AgentOutward.watch("s1", new AgentOutward.Gate(OWN));
        assertEquals(
                AgentOutward.Kind.PUSH,
                AgentOutward.asks("s1", "git push origin HEAD:main").kind());
        assertNull(AgentOutward.asks("s1", "git push origin HEAD"), "its own branch goes");
        assertNull(AgentOutward.asks("s2", "git push origin HEAD:main"));
        AgentOutward.watch("s1", null);
        assertNull(AgentOutward.asks("s1", "git push origin HEAD:main"), "unwatched again");
    }

    @Test
    void ruleKeysRoundTrip() {
        for (AgentOutward.Kind k : AgentOutward.Kind.values()) {
            assertEquals(k, AgentOutward.Kind.ofRule(k.ruleKey()));
            assertTrue(k.ruleKey().startsWith(AgentOutward.RULE_PREFIX));
        }
        assertEquals(
                com.editora.i18n.Messages.tr("agent.outward.rule", AgentOutward.label(AgentOutward.Kind.PUSH)),
                PermissionScopes.describe(AgentOutward.Kind.PUSH.ruleKey()),
                "Settings names a kept class");
        assertNull(AgentOutward.Kind.ofRule("shell:git push"));
        assertNull(AgentOutward.Kind.ofRule("outward:nothing"));
    }
}
