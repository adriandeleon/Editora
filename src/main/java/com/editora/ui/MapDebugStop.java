package com.editora.ui;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.editora.dap.DapModels;
import org.jspecify.annotations.Nullable;

/**
 * What the debugger tells the Project Map: the frame it shows — where the program stopped,
 * or the frame picked since — with the stopped thread's call stack, top first, and whether it stopped on an exception
 * there; no frame while the program runs or no session is paused. {@code values} answers what a frame's locals hold, for
 * the cards that show them (the frame chain, Map gaps round 4, item 1).
 */
record MapDebugStop(
        DapModels.@Nullable StackFrameInfo frame,
        List<DapModels.StackFrameInfo> stack,
        boolean exception,
        FrameValues values,
        boolean ended) {

    /** Nothing is paused. */
    static final MapDebugStop RUNNING = new MapDebugStop(null, List.of(), false);

    /**
     * Nothing is paused because the session ended (or another one starts): unlike a resume, what the last stops showed
     * (the earlier stops' cards and their locals) belongs to a process that is gone.
     */
    static final MapDebugStop ENDED = new MapDebugStop(null, List.of(), false, FrameValues.NONE, true);

    /**
     * Asks what a frame's locals hold: {@code answer} is told their values by name, in the debugger's order, once,
     * on the FX thread, unless the program runs on first; never for a frame with nothing to ask.
     */
    @FunctionalInterface
    interface FrameValues {
        /** Answers nothing. */
        FrameValues NONE = (frame, answer) -> {};

        void ask(DapModels.StackFrameInfo frame, Consumer<Map<String, String>> answer);
    }

    MapDebugStop {
        stack = List.copyOf(stack);
    }

    /** A stop, or a resume, of a session that goes on. */
    MapDebugStop(
            DapModels.@Nullable StackFrameInfo frame,
            List<DapModels.StackFrameInfo> stack,
            boolean exception,
            FrameValues values) {
        this(frame, stack, exception, values, false);
    }

    /** A stop whose frames' values are not asked. */
    MapDebugStop(DapModels.@Nullable StackFrameInfo frame, List<DapModels.StackFrameInfo> stack, boolean exception) {
        this(frame, stack, exception, FrameValues.NONE, false);
    }
}
