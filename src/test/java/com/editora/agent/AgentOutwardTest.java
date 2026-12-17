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

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                // each program the gate knows, by the verb that leaves the machine
                "npx lerna publish from-git|PUBLISH",
                "changesets publish|PUBLISH",
                "sbt publishSigned|PUBLISH",
                "sbt release|PUBLISH",
                "cargo yank foo@1.0.0|PUBLISH",
                "cargo owner --add someone|PUBLISH",
                "twine register dist/x.whl|PUBLISH",
                "twine check dist/*|",
                "flit publish|PUBLISH",
                "hatch publish|PUBLISH",
                "pdm publish|PUBLISH",
                "dart pub publish|PUBLISH",
                "flutter pub publish|PUBLISH",
                "jsr publish|PUBLISH",
                "deno publish|PUBLISH",
                "vsce publish|PUBLISH",
                "ovsx publish -p token|PUBLISH",
                "deno run main.ts|",
                "gem yank foo -v 1.0|PUBLISH",
                "gem owner foo --add a@b|PUBLISH",
                "gem build foo.gemspec|",
                "rake release|PUBLISH",
                "rake test|",
                "dotnet nuget list source|",
                "dotnet push|",
                "dotnet build|",
                "nuget push pkg.nupkg|PUBLISH",
                "nuget delete pkg 1.0|PUBLISH",
                "nuget restore|",
                "pod trunk push Foo.podspec|PUBLISH",
                "pod install|",
                "mix hex.publish|PUBLISH",
                "mix test|",
                "goreleaser|PUBLISH",
                "goreleaser build --snapshot|",
                "jreleaser full-release|PUBLISH",
                "jreleaser announce|PUBLISH",
                "jreleaser config|",
                "podman push quay.io/o/app|PUBLISH",
                "buildah push app docker://x|PUBLISH",
                "nerdctl image push x|PUBLISH",
                "docker image ls|",
                "docker stack ls|",
                "docker compose build --push|PUBLISH",
                "docker buildx build --output type=image,push=true .|PUBLISH",
                "docker build --push -t x .|PUBLISH",
                "docker --context prod push x|PUBLISH",
                "docker|",
                "helm push chart.tgz oci://registry|PUBLISH",
                "helm list|",
                "helm|",
                "helm -n prod uninstall web|DEPLOY",
                "vercel promote url|DEPLOY",
                "vercel --token secret|DEPLOY",
                "vercel rm old|DEPLOY",
                "netlify status|",
                "fly|",
                "fly launch|DEPLOY",
                "fly -a app scale count 2|DEPLOY",
                "fly secrets unset KEY|DEPLOY",
                "fly secrets|",
                "fly status|",
                "oc delete pod x|DEPLOY",
                "kubecolor scale deploy/web --replicas 3|DEPLOY",
                "kubectl|",
                "kubectl --context prod get pods|",
                "tofu apply|DEPLOY",
                "terragrunt run-all apply|DEPLOY",
                "terraform|",
                "terraform state rm aws_instance.x|DEPLOY",
                "terraform state list|",
                "terraform state|",
                "terraform untaint x|DEPLOY",
                "pulumi destroy|DEPLOY",
                "pulumi preview|",
                "cdk deploy|DEPLOY",
                "cdk synth|",
                "serverless deploy|DEPLOY",
                "sls remove|DEPLOY",
                "sls offline|",
                "sam sync --watch|DEPLOY",
                "sam build|",
                "firebase hosting:disable|DEPLOY",
                "firebase serve|",
                "wrangler publish|DEPLOY",
                "wrangler dev|",
                "eb terminate env|DEPLOY",
                "eb status|",
                "kamal redeploy|DEPLOY",
                "kamal app logs|",
                "skaffold run|DEPLOY",
                "skaffold dev|",
                "railway up|DEPLOY",
                "railway logs|",
                "surge ./dist|DEPLOY",
                "gh-pages -d dist|DEPLOY",
                "ansible-playbook site.yml|DEPLOY",
                "cap production deploy|DEPLOY",
                "cap production console|",
                "heroku releases:rollback v12 -a app|DEPLOY",
                "heroku config:set KEY=v|DEPLOY",
                "heroku config:unset KEY|DEPLOY",
                "heroku ps:scale web=2|DEPLOY",
                "heroku apps:destroy --app x|DEPLOY",
                "heroku container:push web|DEPLOY",
                "heroku container:release web|DEPLOY",
                "heroku deploy|DEPLOY",
                "heroku logs --tail -a deploy|",
                "argocd app sync web|DEPLOY",
                "argocd app list|",
                "az webapp create -n x|DEPLOY",
                "az account show|",
                "gcloud compute instances delete x|DEPLOY",
                "aws|",
                "aws s3|",
                "aws s3 ls s3://bucket|",
                "aws s3 rb s3://bucket|DEPLOY",
                "aws --profile prod lambda update-function-code --function-name f|DEPLOY",
                "aws iam create-user --user-name x|DEPLOY",
                "aws iam delete-user --user-name x|DEPLOY",
                "aws ssm put-parameter --name x|DEPLOY",
                "aws sns publish --message hi|DEPLOY",
                "aws cloudformation deploy --stack x|DEPLOY",
                "aws deploy push --app x|DEPLOY",
                "aws ec2 describe-instances|",
                "msmtp a@example.com|MAIL",
                "ssmtp a@example.com|MAIL",
                "swaks --to a@example.com|MAIL",
                "mpack -s hi file a@example.com|MAIL",
                "mailx a@example.com|MAIL",
                "mutt -s hi|MAIL",
                "neomutt|",
                "s-nail -s hi x|MAIL",
                "curl https://example.com|",
                "curl SMTP://smtp.example.com -T m.txt|MAIL",
                "git imap-send|MAIL",
                "git log|",
                // js packages
                "npm|",
                "npm dist-tag add pkg@1.0.0 latest|PUBLISH",
                "npm dist-tag rm pkg beta|PUBLISH",
                "npm dist-tags ls pkg|",
                "npm deprecate pkg@1 old|PUBLISH",
                "yarn npm info pkg|",
                "yarn npm|",
                // maven and gradle
                "mvn deploy:deploy-file -Dfile=x.jar|PUBLISH",
                "mvn gpg:sign-and-deploy-file|PUBLISH",
                "mvn jreleaser:full-release|PUBLISH",
                "mvnd org.example:plugin:publish|PUBLISH",
                "mvn -P deploy install|",
                "mvn -f deploy/pom.xml verify|",
                "gradle publishFooPublicationToMavenLocal|",
                "gradle uploadArchives|PUBLISH",
                "gradle bintrayUpload|PUBLISH",
                "gradlew closeAndReleaseRepository|PUBLISH",
                "gradle -x publish build|",
                "gradle -p publish build|",
                // python -m
                "python3 -m|",
                "python script.py publish|",
                "py -m flit publish|PUBLISH",
                "python -m hatch publish|PUBLISH",
                "python -m poetry build|",
                "python -m twine check dist/*|",
                "python -m pip install twine|",
                // Windows program names
                "npm.cmd publish|PUBLISH",
                "NPM.EXE publish|PUBLISH",
                "gradlew.bat publish|PUBLISH",
                "C:/tools/cargo.exe publish|PUBLISH",
                // dry runs leave nothing outside
                "cargo publish --dry-run|",
                "kubectl apply --dry-run=client -f k8s/|",
                "kubectl apply --dry-run=none -f k8s/|DEPLOY",
                "npm publish --help|",
                "gh --version|"
            })
    void everyKnownProgramIsNamedByItsVerb(
            String command, AgentOutward.@org.jspecify.annotations.Nullable Kind expected) {
        assertEquals(expected, kind(command), command);
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                // global options before the subcommand
                "git -c user.name=x push|OWN_PUSH",
                "git --namespace ns push|OWN_PUSH",
                "git --no-pager push origin|OWN_PUSH",
                "git --git-dir=/other/.git push|PUSH",
                "git --work-tree /other push|PUSH",
                "git --work-tree=/other push|PUSH",
                "git --git-dir /other/.git push|PUSH",
                "git -C|",
                "git|",
                // push options and refspecs
                "git push -- origin HEAD|OWN_PUSH",
                "git push origin -- main|PUSH",
                "git push origin -|PUSH",
                "git push -o ci.skip origin HEAD|OWN_PUSH",
                "git push --push-option ci.skip origin HEAD|OWN_PUSH",
                "git push --repo other origin HEAD|PUSH",
                "git push --receive-pack /x origin HEAD|PUSH",
                "git push --exec /x origin HEAD|PUSH",
                "git push --recurse-submodules=check origin HEAD|OWN_PUSH",
                "git push --force-with-lease=main origin HEAD|PUSH",
                "git push --verbose --quiet --progress --atomic --signed origin HEAD|OWN_PUSH",
                "git push --porcelain --no-thin --ipv4 --no-follow-tags origin HEAD|OWN_PUSH",
                "git push -uv origin HEAD|OWN_PUSH",
                "git push -q|OWN_PUSH",
                "git push -un origin main|",
                "git push -4 origin HEAD|PUSH",
                "git push .origin HEAD|PUSH",
                "git push my_remote.x-1 HEAD|OWN_PUSH",
                "git push origin main:editora/fix-login|PUSH",
                "git push origin editora/fix-login:main|PUSH",
                "git push origin refs/heads/editora/fix-login:refs/heads/editora/fix-login|OWN_PUSH",
                "git push origin refs/heads/editora/fix-login|OWN_PUSH",
                // the forges' api and verbs
                "gh|",
                "gh --repo o/r|",
                "gh pr|",
                "gh nothing create|",
                "gh pr view 3|",
                "gh secret set TOKEN|FORGE",
                "gh label clone o/r|FORGE",
                "gh cache delete --all|FORGE",
                "gh api --method DELETE repos/o/r/x|FORGE",
                "gh api --method=PATCH repos/o/r|FORGE",
                "gh api -XPUT repos/o/r|FORGE",
                "gh api -X GET repos/o/r -f per_page=1|",
                "gh api --method head repos/o/r|",
                "gh api repos/o/r -X|",
                "gh api graphql -F query=@q.graphql|FORGE",
                "gh api repos/o/r --field x=1|FORGE",
                "gh api repos/o/r --raw-field x=1|FORGE",
                "gh api repos/o/r --input body.json|FORGE",
                "glab|",
                "glab -R o/r|",
                "glab api -X PUT projects/1|FORGE",
                "glab api projects/1|",
                "glab mr|",
                "glab ci retry 12|FORGE",
                "glab snippet view 1|",
                // wrappers before the program
                "timeout 10 npm publish|PUBLISH",
                "timeout -s KILL 10 npm publish|PUBLISH",
                "timeout|",
                "sudo|",
                "sudo -u|",
                "env -i HOME=/x npm publish|PUBLISH",
                "nice -n 5 nohup cargo publish|PUBLISH",
                "xargs -n 1 gh pr close|FORGE",
                "--weird=1 npm publish|",
                "=x npm publish|",
                // shells
                "bash|",
                "bash script.sh|",
                "bash -x script.sh|",
                "bash -c|",
                "eval|",
                "eval npm publish|PUBLISH"
            })
    void optionsWrappersAndShellsAreReadAroundTheVerb(
            String command, AgentOutward.@org.jspecify.annotations.Nullable Kind expected) {
        assertEquals(expected, kind(command), command);
    }

    @Test
    void aSessionWithABlankBranchHasEveryPushAsked() {
        assertEquals(
                AgentOutward.Kind.PUSH,
                AgentOutward.classify("git push", " ").getFirst().kind());
        assertEquals(
                AgentOutward.Kind.PUSH,
                AgentOutward.classify("pushd ../x && git push", OWN).getFirst().kind());
    }

    @Test
    void quotesEscapesAndSubstitutionsAreReadLikeTheShell() {
        // Inside double quotes an escaped quote does not end them: the push is text.
        assertEquals(List.of(), AgentOutward.classify("git commit -m \"a \\\" ; git push origin main\"", OWN));
        // An escaped separator does not split; a trailing backslash is kept.
        assertEquals(List.of(), AgentOutward.classify("echo a\\;git push origin main", OWN));
        assertEquals(AgentOutward.Kind.PUBLISH, kind("npm publish \\"));
        // A carriage return splits like a newline; an empty group is skipped.
        assertEquals(AgentOutward.Kind.PUSH, kind("ls\rgit push origin main"));
        assertEquals(AgentOutward.Kind.PUBLISH, kind("{ }; npm publish"));
        // A single quote inside double quotes does not start a quote: the substitution still runs.
        assertEquals(AgentOutward.Kind.FORGE, kind("echo \"it's $(gh pr merge 3)\""));
        // Nested and unterminated substitutions.
        assertEquals(List.of("gh pr merge $(echo 3)"), AgentOutward.substitutions("echo \"$(gh pr merge $(echo 3))\""));
        assertEquals(List.of("gh pr merge 3"), AgentOutward.substitutions("echo \"$(gh pr merge 3"));
        assertEquals(List.of("gh pr merge 3\""), AgentOutward.substitutions("echo \"`gh pr merge 3\""));
        assertEquals(List.of("gh pr merge 3"), AgentOutward.substitutions("echo \"`gh pr merge 3`\""));
        // Plain variables, a lone dollar, an escaped quote, an unclosed single quote: nothing runs.
        assertEquals(List.of(), AgentOutward.substitutions("echo \"$HOME $\""));
        assertEquals(List.of(), AgentOutward.substitutions("echo \"$"));
        assertEquals(AgentOutward.Kind.FORGE, kind("echo \"$(echo $(gh pr merge 3))\""), "read inside one another");
        assertEquals(List.of(), AgentOutward.substitutions("echo \\\"$(gh pr merge 3)\\\""));
        assertEquals(List.of(), AgentOutward.substitutions("echo '$(gh pr merge 3)"));
        assertEquals(List.of(), AgentOutward.substitutions("echo `gh pr merge 3` \\"));
    }

    @Test
    void shellsAreReadFourLevelsDeepAndNoDeeper() {
        assertEquals(AgentOutward.Kind.PUBLISH, kind("eval eval eval eval npm publish"));
        assertEquals(List.of(), AgentOutward.classify("eval eval eval eval eval npm publish", OWN));
        assertEquals(AgentOutward.Kind.PUBLISH, kind("bash --rcfile x -c 'npm publish'"));
        assertEquals(AgentOutward.Kind.FORGE, kind("zsh -c 'gh pr create'"));
        assertEquals(List.of(), AgentOutward.classify("sh -c ''", OWN), "an empty script runs nothing");
    }

    @Test
    void aBlankOrNullSessionIdIsNeverWatched() {
        AgentOutward.watch(" ", new AgentOutward.Gate(OWN));
        assertNull(AgentOutward.gateOf(" "));
        assertNull(AgentOutward.gateOf(null));
        assertNull(AgentOutward.asks(null, "git push origin main"));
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
