package com.editora.objective;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Pattern;

/**
 * The files a plan step is expected to change (C8), as its agent names them: paths under the run's folder with {@code
 * /}, a folder for all under it, {@code *} for part of a name, {@code **} for any folders. Pure.
 */
final class FilePatterns {

    /** Most patterns one step has. */
    static final int MAX = 20;

    /** The longest pattern kept; a longer one is dropped, as cut it would name other files. */
    static final int MAX_LENGTH = 200;

    private FilePatterns() {}

    /** {@code given} as a step keeps them: {@code /}, no leading {@code ./}, blank and repeated ones gone. */
    static List<String> normal(List<String> given) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (String g : given) {
            String p = g.strip().replace('\\', '/');
            while (p.startsWith("./")) {
                p = p.substring(2);
            }
            if (!p.isEmpty() && p.length() <= MAX_LENGTH && out.size() < MAX) {
                out.add(p);
            }
        }
        return List.copyOf(out);
    }

    /** Whether one of {@code patterns} names {@code file}. */
    static boolean match(List<String> patterns, String file) {
        return patterns.stream().anyMatch(p -> matches(p, file));
    }

    static boolean matches(String pattern, String file) {
        if (pattern.equals(".") || pattern.equals(file)) {
            return true;
        }
        boolean glob = pattern.indexOf('*') >= 0 || pattern.indexOf('?') >= 0;
        if (!glob) {
            return file.startsWith(pattern.endsWith("/") ? pattern : pattern + "/");
        }
        List<String> parts = new ArrayList<>();
        StringBuilder plain = new StringBuilder();
        for (int i = 0; i < pattern.length(); i++) {
            char c = pattern.charAt(i);
            if (c != '*' && c != '?') {
                plain.append(c);
                continue;
            }
            parts.add(Pattern.quote(plain.toString()));
            plain.setLength(0);
            if (c == '?') {
                parts.add("[^/]");
            } else if (pattern.startsWith("**/", i)) {
                parts.add("(?:.*/)?");
                i += 2;
            } else if (pattern.startsWith("**", i)) {
                parts.add(".*");
                i++;
            } else {
                parts.add("[^/]*");
            }
        }
        parts.add(Pattern.quote(plain.toString()));
        return Pattern.matches(String.join("", parts) + (pattern.endsWith("/") ? ".*" : ""), file);
    }
}
