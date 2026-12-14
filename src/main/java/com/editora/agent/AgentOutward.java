package com.editora.agent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

/**
 * The ADE's gate on outward actions (H5 of docs/ade-harness-wants.md, decision D4; docs/ade-sessions.md, "Outward
 * actions"): shell commands whose effect leaves the machine and others see, sorted into {@link Kind classes}. A
 * pushed branch, a pull request, a release, a published package, a deploy, a sent mail. Pushing the session's own
 * branch is allowed; every other class asks, in every permission mode, unless the project allows that class.
 *
 * <p>{@link #classify} is pure: it splits a command line where the shell would ({@code &&}, {@code ||}, {@code ;},
 * pipes, {@code &}, subshells, {@code $(…)} and back-ticks, {@code sh -c '…'}) and names each outward part. It reads the
 * line, not what the line runs: a script, an alias or a program it does not know is not seen. It is a gate on the
 * common case, not a sandbox.
 *
 * <p>The ADE turns the gate on for an agent session ({@link #watch}): the agents that run inside Editora (the Claude
 * Code CLI's hook, the Editora Agent's shell tool) ask the user before an outward command of a watched session; the
 * chat asks the rest of its card itself. Thread-safe.
 */
public final class AgentOutward {

    private AgentOutward() {}

    /** A class of outward action. Its {@link #id} names it in a project's allow rule ({@link #ruleKey}). */
    public enum Kind {
        /** A push of the session's own branch (allowed by default, D4). */
        OWN_PUSH("ownPush"),
        /** A push of any other branch or tag, a forced push, a deleted branch, a push to another repository. */
        PUSH("push"),
        /** A pull or merge request, issue, release, comment or other change made with {@code gh} or {@code glab}. */
        FORGE("forge"),
        /** A package published to a registry ({@code npm publish}, {@code mvn deploy}, {@code cargo publish}…). */
        PUBLISH("publish"),
        /** A deploy ({@code vercel}, {@code netlify deploy}, {@code kubectl apply}, {@code terraform apply}…). */
        DEPLOY("deploy"),
        /** A mail sent ({@code git send-email}, {@code sendmail}, {@code mail}…). */
        MAIL("mail");

        /** The class's id: stable, in settings files. */
        public final String id;

        Kind(String id) {
            this.id = id;
        }

        /** The rule a project keeps to allow this class ({@code outward:push}), among its "Always allow" rules. */
        public String ruleKey() {
            return RULE_PREFIX + id;
        }

        /** The class rule {@code key} allows, or null when it is no outward rule. */
        public static @Nullable Kind ofRule(String key) {
            if (!key.startsWith(RULE_PREFIX)) {
                return null;
            }
            String id = key.substring(RULE_PREFIX.length());
            for (Kind k : values()) {
                if (k.id.equals(id)) {
                    return k;
                }
            }
            return null;
        }
    }

    /** The prefix of a project's outward allow rules, kept with its other "Always allow" rules. */
    public static final String RULE_PREFIX = "outward:";

    /** What is allowed with no project rule (D4): pushing the session's own branch. */
    public static final Set<Kind> DEFAULT_ALLOWED = Collections.unmodifiableSet(EnumSet.of(Kind.OWN_PUSH));

    /** What class {@code kind} is, as cards and Settings name it ("pushes to other branches"). */
    public static String label(Kind kind) {
        return com.editora.i18n.Messages.tr("agent.outward.kind." + kind.id);
    }

    /** The mark an outward card's title and a flagged turn's line start with. */
    public static final String MARK = "↗";

    /** One outward part of a command line: its class and the part as written. */
    public record Hit(Kind kind, String part) {}

    /**
     * The gate of a watched agent session: its own branch (null when it has none, as for a chat in the project
     * folder: then every push asks).
     */
    public record Gate(@Nullable String ownBranch) {}

    private static final Map<String, Gate> GATES = new ConcurrentHashMap<>();

    /** Turns the gate of agent session {@code sessionId} on ({@code gate}) or off (null). */
    public static void watch(String sessionId, @Nullable Gate gate) {
        if (sessionId.isBlank()) {
            return;
        }
        if (gate == null) {
            GATES.remove(sessionId);
        } else {
            GATES.put(sessionId, gate);
        }
    }

    /** The gate of agent session {@code sessionId}, or null when it is not watched. */
    public static @Nullable Gate gateOf(@Nullable String sessionId) {
        return sessionId == null ? null : GATES.get(sessionId);
    }

    /**
     * The part of {@code command} that session {@code sessionId}'s agent must ask about before it runs: the first one
     * outside {@link #DEFAULT_ALLOWED}; null when the session is not watched or none is outward. The chat then checks
     * the project's allow rules as it shows the card.
     */
    public static @Nullable Hit asks(@Nullable String sessionId, String command) {
        Gate gate = gateOf(sessionId);
        return gate == null ? null : firstAsked(command, gate.ownBranch(), DEFAULT_ALLOWED);
    }

    /** Forgets every gate (tests). */
    static void clear() {
        GATES.clear();
    }

    /** The first outward part of {@code command} whose class {@code allowed} does not hold, or null. Pure. */
    public static @Nullable Hit firstAsked(String command, @Nullable String ownBranch, Set<Kind> allowed) {
        for (Hit h : classify(command, ownBranch)) {
            if (!allowed.contains(h.kind())) {
                return h;
            }
        }
        return null;
    }

    /** Every outward part of {@code command}, in order. {@code ownBranch} is the session's own branch, or null. Pure. */
    public static List<Hit> classify(String command, @Nullable String ownBranch) {
        List<Hit> out = new ArrayList<>();
        classify(command, ownBranch, out, 0);
        return out;
    }

    /** How deep {@code sh -c} and {@code $(…)} are read inside one another. */
    private static final int MAX_DEPTH = 4;

    private static void classify(String command, @Nullable String ownBranch, List<Hit> out, int depth) {
        if (depth > MAX_DEPTH || command.isBlank()) {
            return;
        }
        String own = ownBranch;
        for (String part : parts(command)) {
            List<String> words = AgentGuards.words(part);
            if (!words.isEmpty()
                    && (words.getFirst().equals("cd") || words.getFirst().equals("pushd"))) {
                own = null; // in another folder, a plain push may be another repository's
            }
            Kind k = kindOf(words, own, out, depth);
            if (k != null) {
                out.add(new Hit(k, part.strip()));
            }
        }
        for (String inner : substitutions(command)) {
            classify(inner, ownBranch, out, depth + 1);
        }
    }

    /**
     * {@code line} split where the shell runs one command after another: at {@code ;}, {@code &}, {@code |},
     * newlines, parentheses and back-ticks outside quotes.
     */
    static List<String> parts(String line) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        char quote = 0;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quote != 0) {
                cur.append(c);
                if (c == quote) {
                    quote = 0;
                } else if (c == '\\' && quote == '"' && i + 1 < line.length()) {
                    cur.append(line.charAt(++i));
                }
            } else if (c == '\\' && i + 1 < line.length()) {
                cur.append(c).append(line.charAt(++i));
            } else if (c == '\'' || c == '"') {
                quote = c;
                cur.append(c);
            } else if (c == ';' || c == '&' || c == '|' || c == '\n' || c == '\r' || c == '(' || c == ')' || c == '`') {
                if (!cur.toString().isBlank()) {
                    out.add(cur.toString());
                }
                cur.setLength(0);
            } else {
                cur.append(c);
            }
        }
        if (!cur.toString().isBlank()) {
            out.add(cur.toString());
        }
        return out;
    }

    /**
     * The commands {@code $(…)} and back-ticks run inside double quotes, where {@link #parts} keeps them as text
     * ({@code echo "$(git push)"}); single quotes run nothing.
     */
    static List<String> substitutions(String line) {
        List<String> out = new ArrayList<>();
        boolean inDouble = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '\\' && i + 1 < line.length()) {
                i++;
            } else if (c == '\'' && !inDouble) {
                int end = line.indexOf('\'', i + 1);
                i = end < 0 ? line.length() : end;
            } else if (c == '"') {
                inDouble = !inDouble;
            } else if (inDouble && c == '$' && i + 1 < line.length() && line.charAt(i + 1) == '(') {
                int depth = 0;
                int start = i + 2;
                int j = i + 1;
                for (; j < line.length(); j++) {
                    char d = line.charAt(j);
                    if (d == '(') {
                        depth++;
                    } else if (d == ')' && --depth == 0) {
                        break;
                    }
                }
                out.add(line.substring(start, Math.min(j, line.length())));
                i = j;
            } else if (inDouble && c == '`') {
                int end = line.indexOf('`', i + 1);
                out.add(line.substring(i + 1, end < 0 ? line.length() : end));
                i = end < 0 ? line.length() : end;
            }
        }
        return out;
    }

    /** Programs that run the command after them (their own options first). */
    private static final Set<String> WRAPPERS = Set.of(
            "env",
            "sudo",
            "doas",
            "command",
            "builtin",
            "exec",
            "nohup",
            "nice",
            "time",
            "timeout",
            "xargs",
            "npx",
            "bunx",
            "pnpx",
            "stdbuf",
            "caffeinate",
            "setsid");

    /** Options of {@link #WRAPPERS} that take a value. */
    private static final Set<String> WRAPPER_VALUE_OPTIONS =
            Set.of("-n", "-u", "-g", "-I", "-P", "-L", "-d", "-s", "-E", "-k", "--signal", "-p", "--package", "-C");

    private static final Set<String> SHELLS = Set.of("sh", "bash", "zsh", "dash", "ksh", "fish", "ash");

    private static @Nullable Kind kindOf(List<String> words, @Nullable String ownBranch, List<Hit> out, int depth) {
        int i = 0;
        boolean viaXargs = false;
        while (i < words.size()) {
            String w = words.get(i);
            String b = base(w);
            if (w.contains("=") && !w.startsWith("-") && !w.startsWith("=")) {
                i++; // VAR=value before the program
            } else if (WRAPPERS.contains(b)) {
                viaXargs |= b.equals("xargs");
                i++;
                boolean timeout = b.equals("timeout");
                while (i < words.size() && words.get(i).startsWith("-")) {
                    i += WRAPPER_VALUE_OPTIONS.contains(words.get(i)) ? 2 : 1;
                }
                if (timeout && i < words.size()) {
                    i++; // its duration
                }
            } else {
                break;
            }
        }
        if (i >= words.size()) {
            return null;
        }
        String program = base(words.get(i));
        List<String> args = words.subList(i + 1, words.size());
        if (args.contains("--help") || args.contains("--version")) {
            return null;
        }
        if (SHELLS.contains(program) || program.equals("eval")) {
            String inner = shellCommand(program, args);
            if (inner != null) {
                classify(inner, ownBranch, out, depth + 1);
            }
            return null;
        }
        Kind k = switch (program) {
            case "git" -> git(args, ownBranch);
            case "gh" -> gh(args);
            case "glab" -> glab(args);
            case "npm", "pnpm", "yarn", "bun" -> jsPackages(args);
            case "lerna", "changeset", "changesets" -> has(positionals(args), "publish") ? Kind.PUBLISH : null;
            case "mvn", "mvnw", "mvnd" -> maven(args);
            case "gradle", "gradlew" -> gradle(args);
            case "sbt" -> anyPositional(args, "publish", "publishSigned", "release") ? Kind.PUBLISH : null;
            case "cargo" -> first(args, "publish", "yank", "owner") ? Kind.PUBLISH : null;
            case "twine" -> first(args, "upload", "register") ? Kind.PUBLISH : null;
            case "poetry", "flit", "hatch", "uv", "pdm", "dart", "flutter", "jsr", "deno", "vsce", "ovsx" ->
                has(positionals(args), "publish") ? Kind.PUBLISH : null;
            case "python", "python3", "py" -> python(args);
            case "gem" -> first(args, "push", "yank", "owner") ? Kind.PUBLISH : null;
            case "rake" -> anyPositional(args, "release") ? Kind.PUBLISH : null;
            case "dotnet" -> has(positionals(args), "nuget") && has(positionals(args), "push") ? Kind.PUBLISH : null;
            case "nuget" -> first(args, "push", "delete") ? Kind.PUBLISH : null;
            case "pod" -> first(args, "trunk") ? Kind.PUBLISH : null;
            case "mix" -> anyPositional(args, "hex.publish") ? Kind.PUBLISH : null;
            case "goreleaser" -> first(args, "release") || positionals(args).isEmpty() ? Kind.PUBLISH : null;
            case "jreleaser" ->
                first(args, "release", "full-release", "deploy", "publish", "announce") ? Kind.PUBLISH : null;
            case "docker", "podman", "buildah", "nerdctl" -> containers(args);
            case "helm" -> helm(args);
            case "vercel" -> vercel(args);
            case "netlify" -> first(args, "deploy") ? Kind.DEPLOY : null;
            case "fly", "flyctl" -> fly(args);
            case "kubectl", "oc", "kubecolor" -> kubectl(args);
            case "terraform", "tofu", "terragrunt" -> terraform(args);
            case "pulumi" -> first(args, "up", "update", "destroy", "import") ? Kind.DEPLOY : null;
            case "cdk" -> first(args, "deploy", "destroy") ? Kind.DEPLOY : null;
            case "serverless", "sls" -> first(args, "deploy", "remove") ? Kind.DEPLOY : null;
            case "sam" -> first(args, "deploy", "delete", "sync") ? Kind.DEPLOY : null;
            case "firebase" -> first(args, "deploy", "hosting:disable") ? Kind.DEPLOY : null;
            case "wrangler" -> anyPositional(args, "deploy", "publish") ? Kind.DEPLOY : null;
            case "eb" -> first(args, "deploy", "terminate", "create") ? Kind.DEPLOY : null;
            case "kamal" -> first(args, "deploy", "rollback", "setup", "redeploy") ? Kind.DEPLOY : null;
            case "skaffold" -> first(args, "run", "deploy", "delete", "apply") ? Kind.DEPLOY : null;
            case "railway" -> first(args, "up", "deploy", "redeploy") ? Kind.DEPLOY : null;
            case "surge", "gh-pages", "ansible-playbook" -> Kind.DEPLOY;
            case "cap" -> anyPositional(args, "deploy") ? Kind.DEPLOY : null;
            case "heroku" -> heroku(args);
            case "argocd" -> anyPositional(args, "sync") ? Kind.DEPLOY : null;
            case "aws" -> aws(args);
            case "gcloud", "az" -> anyPositional(args, "deploy", "create", "delete", "update") ? Kind.DEPLOY : null;
            case "sendmail", "msmtp", "ssmtp", "swaks", "mpack" -> Kind.MAIL;
            case "mail", "mailx", "mutt", "neomutt", "s-nail" ->
                args.contains("-s") || args.stream().anyMatch(a -> a.contains("@")) ? Kind.MAIL : null;
            case "curl" -> curl(args);
            default -> null;
        };
        if (k == Kind.OWN_PUSH && viaXargs) {
            return Kind.PUSH; // xargs adds words read from its input: the refs are not known
        }
        if (k != null && k != Kind.OWN_PUSH && k != Kind.PUSH && dryRun(args)) {
            return null; // nothing leaves the machine
        }
        return k;
    }

    private static boolean dryRun(List<String> args) {
        for (String a : args) {
            if (a.equals("--dry-run") || (a.startsWith("--dry-run=") && !a.equals("--dry-run=none"))) {
                return true;
            }
        }
        return false;
    }

    /** The command {@code sh -c '…'} or {@code eval …} runs, or null. */
    private static @Nullable String shellCommand(String program, List<String> args) {
        if (program.equals("eval")) {
            return args.isEmpty() ? null : String.join(" ", args);
        }
        for (int k = 0; k < args.size(); k++) {
            String a = args.get(k);
            if (a.startsWith("-") && !a.startsWith("--") && a.indexOf('c') > 0) {
                List<String> rest = args.subList(k + 1, args.size());
                // One word is the quoted script; more are a script whose quotes an agent's report already took off.
                return rest.isEmpty() ? null : rest.size() == 1 ? rest.getFirst() : String.join(" ", rest);
            }
        }
        return null;
    }

    // --- git ---------------------------------------------------------------------------------------------

    private static @Nullable Kind git(List<String> args, @Nullable String ownBranch) {
        int i = 0;
        boolean elsewhere = false; // -C, --git-dir, --work-tree: maybe another repository
        while (i < args.size() && args.get(i).startsWith("-")) {
            String a = args.get(i);
            if (a.equals("-C") || a.equals("--git-dir") || a.equals("--work-tree")) {
                elsewhere = true;
                i += 2;
            } else if (a.startsWith("--git-dir=") || a.startsWith("--work-tree=")) {
                elsewhere = true;
                i++;
            } else {
                i += a.equals("-c") || a.equals("--namespace") ? 2 : 1;
            }
        }
        if (i >= args.size()) {
            return null;
        }
        String sub = args.get(i);
        List<String> rest = args.subList(i + 1, args.size());
        return switch (sub) {
            case "push" -> push(rest, elsewhere ? null : ownBranch);
            case "send-email", "imap-send" -> Kind.MAIL;
            default -> null;
        };
    }

    /** Options of {@code git push} that take a value as the next word. */
    private static final Set<String> PUSH_VALUE_OPTIONS =
            Set.of("-o", "--push-option", "--repo", "--receive-pack", "--exec");

    /**
     * A {@code git push}'s class: its own branch ({@link Kind#OWN_PUSH}) when it names a remote by name (or none) and
     * pushes only the current branch or {@code ownBranch} to a branch of the same name; else {@link Kind#PUSH}.
     * Null for a dry run.
     */
    private static @Nullable Kind push(List<String> args, @Nullable String ownBranch) {
        List<String> positional = new ArrayList<>();
        boolean other = false;
        for (int k = 0; k < args.size(); k++) {
            String a = args.get(k);
            if (a.equals("--")) {
                positional.addAll(args.subList(k + 1, args.size()));
                break;
            }
            if (!a.startsWith("-") || a.equals("-")) {
                positional.add(a);
                continue;
            }
            if (a.equals("-n") || a.equals("--dry-run")) {
                return null; // nothing leaves the machine
            }
            if (PUSH_VALUE_OPTIONS.contains(a)) {
                other |= !a.equals("-o") && !a.equals("--push-option");
                k++;
                continue;
            }
            if (a.startsWith("--")) {
                String name = a.contains("=") ? a.substring(0, a.indexOf('=')) : a;
                switch (name) {
                    case "--set-upstream",
                            "--verbose",
                            "--quiet",
                            "--progress",
                            "--no-progress",
                            "--porcelain",
                            "--no-verify",
                            "--verify",
                            "--atomic",
                            "--no-atomic",
                            "--ipv4",
                            "--ipv6",
                            "--push-option",
                            "--signed",
                            "--no-signed",
                            "--no-follow-tags",
                            "--no-force-with-lease",
                            "--no-thin",
                            "--thin",
                            "--recurse-submodules" -> {}
                    default -> other = true; // --force*, --delete, --all, --mirror, --tags, --prune, --repo=…
                }
            } else {
                for (char f : a.substring(1).toCharArray()) {
                    if (f == 'n') {
                        return null;
                    }
                    if (f != 'u' && f != 'v' && f != 'q') {
                        other = true; // -f, -d, -4/-6 are harmless but rare: asked
                    }
                }
            }
        }
        if (other || ownBranch == null || ownBranch.isBlank()) {
            return Kind.PUSH;
        }
        if (!positional.isEmpty() && !plainRemote(positional.getFirst())) {
            return Kind.PUSH; // a URL or a path: another repository
        }
        for (String spec : positional.subList(Math.min(1, positional.size()), positional.size())) {
            if (!ownRef(spec, ownBranch)) {
                return Kind.PUSH;
            }
        }
        return Kind.OWN_PUSH;
    }

    /** A remote named in the repository's configuration ({@code origin}), not a URL or a path. */
    private static boolean plainRemote(String remote) {
        return !remote.isEmpty()
                && remote.chars().allMatch(c -> Character.isLetterOrDigit(c) || c == '-' || c == '_' || c == '.')
                && !remote.startsWith(".");
    }

    /** Whether refspec {@code spec} pushes to the session's own branch ({@code HEAD}, the branch, or src:branch). */
    private static boolean ownRef(String spec, String ownBranch) {
        if (spec.startsWith("+") || spec.startsWith(":")) {
            return false; // forced, or a deleted ref
        }
        int colon = spec.indexOf(':');
        String src = colon < 0 ? spec : spec.substring(0, colon);
        String dst = colon < 0 ? spec : spec.substring(colon + 1);
        String own = branchName(ownBranch);
        if (colon < 0) {
            return src.equals("HEAD") || branchName(src).equals(own);
        }
        return (src.equals("HEAD") || branchName(src).equals(own))
                && branchName(dst).equals(own);
    }

    private static String branchName(String ref) {
        return ref.startsWith("refs/heads/") ? ref.substring("refs/heads/".length()) : ref;
    }

    // --- forges ------------------------------------------------------------------------------------------

    private static final Map<String, Set<String>> GH_WRITES = Map.ofEntries(
            Map.entry("pr", Set.of("create", "new", "merge", "close", "reopen", "comment", "review", "edit", "ready")),
            Map.entry(
                    "issue",
                    Set.of(
                            "create",
                            "new",
                            "close",
                            "reopen",
                            "comment",
                            "edit",
                            "delete",
                            "transfer",
                            "lock",
                            "unlock",
                            "pin",
                            "unpin",
                            "develop")),
            Map.entry("release", Set.of("create", "new", "delete", "edit", "upload", "delete-asset")),
            Map.entry(
                    "repo",
                    Set.of(
                            "create",
                            "new",
                            "delete",
                            "edit",
                            "rename",
                            "archive",
                            "unarchive",
                            "sync",
                            "fork",
                            "deploy-key")),
            Map.entry("gist", Set.of("create", "new", "edit", "delete", "rename")),
            Map.entry("workflow", Set.of("run", "enable", "disable")),
            Map.entry("run", Set.of("rerun", "cancel", "delete")),
            Map.entry("secret", Set.of("set", "delete", "remove")),
            Map.entry("variable", Set.of("set", "delete", "remove")),
            Map.entry("label", Set.of("create", "edit", "delete", "clone")),
            Map.entry("cache", Set.of("delete")));

    private static final Map<String, Set<String>> GLAB_WRITES = Map.ofEntries(
            Map.entry(
                    "mr",
                    Set.of(
                            "create", "new", "merge", "accept", "close", "reopen", "note", "comment", "approve",
                            "revoke", "update", "delete", "rebase")),
            Map.entry("issue", Set.of("create", "new", "close", "reopen", "note", "comment", "update", "delete")),
            Map.entry("release", Set.of("create", "new", "delete", "upload", "update")),
            Map.entry("repo", Set.of("create", "new", "delete", "archive", "fork", "transfer")),
            Map.entry("snippet", Set.of("create", "new")),
            Map.entry("ci", Set.of("run", "retry", "cancel", "delete", "trigger")),
            Map.entry("variable", Set.of("set", "delete", "update")),
            Map.entry("label", Set.of("create", "delete")));

    private static @Nullable Kind gh(List<String> args) {
        List<String> p = positionals(args, Set.of("-R", "--repo", "--hostname"));
        if (p.isEmpty()) {
            return null;
        }
        if (p.getFirst().equals("api")) {
            return apiWrites(args) ? Kind.FORGE : null;
        }
        Set<String> verbs = GH_WRITES.get(p.getFirst());
        return verbs != null && p.size() > 1 && verbs.contains(p.get(1)) ? Kind.FORGE : null;
    }

    private static @Nullable Kind glab(List<String> args) {
        List<String> p = positionals(args, Set.of("-R", "--repo"));
        if (p.isEmpty()) {
            return null;
        }
        if (p.getFirst().equals("api")) {
            return apiWrites(args) ? Kind.FORGE : null;
        }
        Set<String> verbs = GLAB_WRITES.get(p.getFirst());
        return verbs != null && p.size() > 1 && verbs.contains(p.get(1)) ? Kind.FORGE : null;
    }

    /** Whether a {@code gh api} / {@code glab api} call writes: a method other than GET, or fields (which POST). */
    private static boolean apiWrites(List<String> args) {
        for (int k = 0; k < args.size(); k++) {
            String a = args.get(k);
            String method = null;
            if ((a.equals("-X") || a.equals("--method")) && k + 1 < args.size()) {
                method = args.get(k + 1);
            } else if (a.startsWith("--method=")) {
                method = a.substring("--method=".length());
            } else if (a.startsWith("-X") && a.length() > 2) {
                method = a.substring(2);
            }
            if (method != null) {
                return !method.equalsIgnoreCase("GET") && !method.equalsIgnoreCase("HEAD");
            }
        }
        for (String a : args) {
            if (a.equals("-f")
                    || a.equals("-F")
                    || a.startsWith("--field")
                    || a.startsWith("--raw-field")
                    || a.startsWith("--input")) {
                return true;
            }
        }
        return false;
    }

    // --- packages ----------------------------------------------------------------------------------------

    private static @Nullable Kind jsPackages(List<String> args) {
        List<String> p = positionals(args);
        if (p.isEmpty()) {
            return null;
        }
        String verb = p.getFirst().equals("npm") && p.size() > 1 ? p.get(1) : p.getFirst(); // yarn npm publish
        if (verb.equals("dist-tag") || verb.equals("dist-tags")) {
            return p.contains("add") || p.contains("rm") ? Kind.PUBLISH : null;
        }
        return switch (verb) {
            case "publish", "unpublish", "deprecate" -> Kind.PUBLISH;
            default -> null;
        };
    }

    private static @Nullable Kind maven(List<String> args) {
        for (String a : positionals(args, Set.of("-f", "--file", "-s", "--settings", "-pl", "--projects", "-P"))) {
            if (a.equals("deploy")
                    || a.startsWith("deploy:")
                    || a.equals("release:perform")
                    || a.contains(":sign-and-deploy-file")
                    || a.startsWith("jreleaser:")
                    || a.endsWith(":publish")) {
                return Kind.PUBLISH;
            }
        }
        return null;
    }

    private static @Nullable Kind gradle(List<String> args) {
        for (String a : positionals(args, Set.of("-p", "--project-dir", "-x", "--exclude-task"))) {
            String task = a.substring(a.lastIndexOf(':') + 1);
            if ((task.startsWith("publish") && !task.endsWith("ToMavenLocal") && !task.equals("publishToMavenLocal"))
                    || task.equals("uploadArchives")
                    || task.equals("bintrayUpload")
                    || task.equals("closeAndReleaseRepository")) {
                return Kind.PUBLISH;
            }
        }
        return null;
    }

    private static @Nullable Kind python(List<String> args) {
        int m = args.indexOf("-m");
        if (m < 0 || m + 1 >= args.size()) {
            return null;
        }
        List<String> rest = args.subList(m + 2, args.size());
        return switch (args.get(m + 1)) {
            case "twine" -> first(rest, "upload", "register") ? Kind.PUBLISH : null;
            case "flit", "hatch", "poetry" -> has(positionals(rest), "publish") ? Kind.PUBLISH : null;
            default -> null;
        };
    }

    private static @Nullable Kind containers(List<String> args) {
        List<String> p = positionals(args, Set.of("--context", "-H", "--host", "-c", "--config"));
        if (p.isEmpty()) {
            return null;
        }
        if (p.getFirst().equals("push")
                || (p.size() > 1 && p.getFirst().equals("image") && p.get(1).equals("push"))) {
            return Kind.PUBLISH;
        }
        if (p.size() > 1 && p.getFirst().equals("stack") && p.get(1).equals("deploy")) {
            return Kind.DEPLOY;
        }
        boolean build =
                p.getFirst().equals("build") || (p.size() > 1 && p.get(1).equals("build"));
        return build && (args.contains("--push") || args.stream().anyMatch(a -> a.contains("push=true")))
                ? Kind.PUBLISH
                : null;
    }

    // --- deploys -----------------------------------------------------------------------------------------

    private static @Nullable Kind helm(List<String> args) {
        List<String> p = positionals(args, Set.of("-n", "--namespace", "--kube-context", "--kubeconfig"));
        if (p.isEmpty()) {
            return null;
        }
        return switch (p.getFirst()) {
            case "install", "upgrade", "uninstall", "delete", "rollback" -> Kind.DEPLOY;
            case "push" -> Kind.PUBLISH;
            default -> null;
        };
    }

    /** {@code vercel} on its own deploys, as do {@code deploy}, {@code --prod}, promote, rollback and the like. */
    private static @Nullable Kind vercel(List<String> args) {
        List<String> p = positionals(args, Set.of("--token", "--scope", "-t", "-S", "--cwd", "-A", "--local-config"));
        if (p.isEmpty()) {
            return Kind.DEPLOY;
        }
        return switch (p.getFirst()) {
            case "deploy", "promote", "rollback", "redeploy", "alias", "remove", "rm" -> Kind.DEPLOY;
            default -> null;
        };
    }

    private static final Set<String> KUBE_WRITES = Set.of(
            "apply",
            "create",
            "delete",
            "replace",
            "patch",
            "scale",
            "rollout",
            "set",
            "edit",
            "label",
            "annotate",
            "run",
            "expose",
            "drain",
            "cordon",
            "uncordon",
            "taint",
            "autoscale");

    private static @Nullable Kind fly(List<String> args) {
        List<String> p = positionals(args, Set.of("-a", "--app", "-c", "--config"));
        if (p.isEmpty()) {
            return null;
        }
        return switch (p.getFirst()) {
            case "deploy", "launch", "scale", "destroy" -> Kind.DEPLOY;
            case "secrets" -> p.size() > 1 && Set.of("set", "unset", "import").contains(p.get(1)) ? Kind.DEPLOY : null;
            default -> null;
        };
    }

    private static @Nullable Kind kubectl(List<String> args) {
        List<String> p = positionals(
                args,
                Set.of("-n", "--namespace", "--context", "--kubeconfig", "--cluster", "--user", "-s", "--server"));
        return !p.isEmpty() && KUBE_WRITES.contains(p.getFirst()) ? Kind.DEPLOY : null;
    }

    private static @Nullable Kind terraform(List<String> args) {
        List<String> p = positionals(args);
        if (p.isEmpty()) {
            return null;
        }
        return switch (p.getFirst()) {
            case "apply", "destroy", "import", "taint", "untaint", "run-all" -> Kind.DEPLOY;
            case "state" ->
                p.size() > 1 && Set.of("rm", "mv", "push", "replace-provider").contains(p.get(1)) ? Kind.DEPLOY : null;
            default -> null;
        };
    }

    private static @Nullable Kind heroku(List<String> args) {
        for (String a : positionals(args, Set.of("-a", "--app", "-r", "--remote"))) {
            if (a.startsWith("releases:rollback")
                    || a.startsWith("config:set")
                    || a.startsWith("config:unset")
                    || a.startsWith("ps:scale")
                    || a.startsWith("apps:destroy")
                    || a.startsWith("container:push")
                    || a.startsWith("container:release")
                    || a.equals("deploy")) {
                return Kind.DEPLOY;
            }
        }
        return null;
    }

    private static @Nullable Kind aws(List<String> args) {
        List<String> p = positionals(args, Set.of("--profile", "--region", "--output", "--endpoint-url"));
        if (p.size() < 2) {
            return null;
        }
        String op = p.get(1);
        if (p.getFirst().equals("s3")) {
            return Set.of("cp", "sync", "mv", "rm", "rb", "mb").contains(op) ? Kind.DEPLOY : null;
        }
        return op.equals("deploy")
                        || op.startsWith("create-")
                        || op.startsWith("delete-")
                        || op.startsWith("update-")
                        || op.startsWith("put-")
                        || op.startsWith("publish")
                        || p.getFirst().equals("deploy")
                ? Kind.DEPLOY
                : null;
    }

    private static @Nullable Kind curl(List<String> args) {
        for (String a : args) {
            String l = a.toLowerCase(Locale.ROOT);
            if (l.startsWith("--mail-rcpt") || l.startsWith("smtp://") || l.startsWith("smtps://")) {
                return Kind.MAIL;
            }
        }
        return null;
    }

    // --- words -------------------------------------------------------------------------------------------

    /** {@code args} without options; {@code valued} are options whose value is the next word. */
    private static List<String> positionals(List<String> args, Set<String> valued) {
        List<String> out = new ArrayList<>();
        for (int k = 0; k < args.size(); k++) {
            String a = args.get(k);
            if (a.startsWith("-") && a.length() > 1) {
                if (valued.contains(a)) {
                    k++;
                }
            } else {
                out.add(a);
            }
        }
        return out;
    }

    private static List<String> positionals(List<String> args) {
        return positionals(args, Set.of());
    }

    /** Whether the first positional of {@code args} is one of {@code verbs}. */
    private static boolean first(List<String> args, String... verbs) {
        List<String> p = positionals(args);
        return !p.isEmpty() && List.of(verbs).contains(p.getFirst());
    }

    /** Whether any positional of {@code args} is one of {@code verbs}. */
    private static boolean anyPositional(List<String> args, String... verbs) {
        for (String a : positionals(args)) {
            if (List.of(verbs).contains(a)) {
                return true;
            }
        }
        return false;
    }

    private static boolean has(List<String> words, String word) {
        return words.contains(word);
    }

    /** A program's name without its folder or Windows extension, lower-cased. */
    private static String base(String program) {
        String p = program.replace('\\', '/');
        p = p.substring(p.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
        for (String ext : List.of(".exe", ".cmd", ".bat")) {
            if (p.endsWith(ext)) {
                return p.substring(0, p.length() - ext.length());
            }
        }
        return p;
    }
}
