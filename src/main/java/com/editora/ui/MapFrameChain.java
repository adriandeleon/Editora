package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import com.editora.dap.DapModels;

/**
 * Which frames of a stopped thread's call stack the Project Map shows as cards (the debugger's frame chain, Map gaps
 * round 4, item 1). Pure: the frames with a file of the project, top first, at most {@link #MAX_CARDS} of them, and
 * always the frame the debugger shows when it is one — the run ending at it when it sits deeper than that.
 */
final class MapFrameChain {

    /** The most frames shown as cards at once: the Map holds eight cards, the chain leaves room for others. */
    static final int MAX_CARDS = 4;

    /** The most earlier stops' cards kept on the Map: the oldest goes when another joins them. */
    static final int MAX_EARLIER = 3;

    private MapFrameChain() {}

    /**
     * The indexes in {@code stack} of the frames shown as cards, top first: those with a file {@code inProject} accepts
     * (no label, no folded run, no library or in-memory code), the first {@code max} of them — or, when the frame whose
     * id is {@code shownId} comes later, the {@code max} that end at it.
     */
    static List<Integer> frames(List<DapModels.StackFrameInfo> stack, int shownId, Predicate<Path> inProject, int max) {
        List<Integer> project = new ArrayList<>();
        int shown = -1;
        for (int i = 0; i < stack.size(); i++) {
            DapModels.StackFrameInfo frame = stack.get(i);
            Path file = frame.file();
            if (file == null || MapCallStack.onlyLabels(frame) || !inProject.test(file)) {
                continue;
            }
            if (frame.id() == shownId) {
                shown = project.size();
            }
            project.add(i);
        }
        if (max <= 0 || project.isEmpty()) {
            return List.of();
        }
        int start = shown < max ? 0 : shown - max + 1;
        return List.copyOf(project.subList(start, Math.min(project.size(), start + max)));
    }

    /**
     * Whether the frames at {@code caller} and {@code callee} (indexes in the stack, the caller below) are next to each
     * other: the caller called it directly. Frames between them — library code, labels — make the call indirect.
     */
    static boolean direct(int callee, int caller) {
        return caller == callee + 1;
    }
}
