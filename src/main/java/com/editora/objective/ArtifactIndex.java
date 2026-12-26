package com.editora.objective;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Everything an objective leaves behind to read (C13): its plan, its roles' reports, its decisions written as records,
 * the output its checks printed and the documents and diagrams it changed. Only a list of where each is; nothing is
 * copied or kept twice. Pure.
 */
public final class ArtifactIndex {

    private ArtifactIndex() {}

    /** What an item is. */
    public enum Kind {
        /** The plan as it stands; {@code id} is empty. */
        PLAN,
        /** What a role reported ({@link Artifact}); {@code id} is the artifact's. */
        REPORT,
        /** A decision written as an architecture decision record; {@code id} is the decision's, {@code title} its file. */
        ADR,
        /** What a check printed; {@code id} is the evidence's. */
        OUTPUT,
        /** A document or diagram a turn changed; {@code id} is its file. */
        DOCUMENT
    }

    /**
     * One of them.
     *
     * @param runId whose it is; empty for the lead or for none
     * @param at when it was made or last changed (epoch ms), 0 when not known
     */
    public record Item(Kind kind, String id, String title, String runId, long at) {}

    /** The endings of the files listed as documents: prose and diagrams, not code. */
    private static final Set<String> DOCUMENTS =
            Set.of("md", "adoc", "rst", "svg", "puml", "plantuml", "mmd", "drawio", "pdf", "png");

    /** Most documents listed: the newest. */
    static final int MAX_DOCUMENTS = 50;

    /** {@code o}'s artifacts, the newest first, the plan before all. */
    public static List<Item> of(Objective o) {
        List<Item> out = new ArrayList<>();
        o.artifacts().forEach(a -> out.add(new Item(Kind.REPORT, a.id(), a.title(), a.runId(), a.at())));
        Set<String> records = new java.util.HashSet<>();
        for (Decision d : o.decisions()) {
            if (!d.adr().isEmpty()) {
                records.add(d.adr());
                out.add(new Item(Kind.ADR, d.id(), d.adr(), d.runId(), d.answeredAt()));
            }
        }
        for (Evidence e : o.evidence()) {
            if (e.output()) {
                out.add(new Item(Kind.OUTPUT, e.id(), e.command(), e.runId(), e.finishedAt()));
            }
        }
        Map<String, Item> documents = new LinkedHashMap<>();
        for (TurnRecord t : o.landed().turns()) {
            for (String file : t.files()) {
                if (document(file) && !records.contains(file)) { // a record is listed as one
                    Item was = documents.get(file);
                    if (was == null || was.at() <= t.endedAt()) {
                        documents.put(file, new Item(Kind.DOCUMENT, file, file, t.runId(), t.endedAt()));
                    }
                }
            }
        }
        documents.values().stream()
                .sorted(Comparator.comparingLong(Item::at).reversed())
                .limit(MAX_DOCUMENTS)
                .forEach(out::add);
        out.sort(Comparator.comparingLong(Item::at).reversed());
        if (o.plan().exists()) {
            out.addFirst(new Item(Kind.PLAN, "", "r" + o.plan().revision(), "", 0));
        }
        return out;
    }

    private static boolean document(String file) {
        int dot = file.lastIndexOf('.');
        return dot > file.lastIndexOf('/')
                && DOCUMENTS.contains(file.substring(dot + 1).toLowerCase(Locale.ROOT));
    }
}
