package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.agent.AcpJson;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/** Uncommitted A/B probe: transcript streaming with tool calls. */
@Tag("fx")
@ExtendWith(OffFxInPlace.class)
class AdeStreamProbeFxTest {

    private static long run() throws Exception {
        TranscriptModel model = new TranscriptModel();
        Stage[] st = new Stage[1];
        AdeTranscript view = FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, l -> {});
            st[0] = new Stage();
            st[0].setScene(new Scene(new StackPane(t), 900, 700));
            st[0].show();
            t.attach();
            return t;
        });
        long t0 = System.nanoTime();
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.UserPrompt("Explain", null, false));
        });
        for (int i = 0; i < 400; i++) {
            int n = i;
            FxTestSupport.runOnFx(() -> {
                if (n % 4 == 3) {
                    String id = "c" + n;
                    model.add(new TranscriptEvent.ToolCall(
                            new AcpJson.ToolCall(id, "Run ls " + n, "execute", "pending", List.of(), "", "ls -la")));
                    model.add(new TranscriptEvent.ToolCall(
                            new AcpJson.ToolCall(id, null, null, "in_progress", List.of(), "a\nb", null)));
                    model.add(new TranscriptEvent.ToolCall(
                            new AcpJson.ToolCall(id, null, null, "completed", List.of(), "a\nb\nc", null)));
                }
                model.add(new TranscriptEvent.AgentText("Paragraph " + n + " explains **one** step with `code`.\n\n"));
                view.flow().layout();
                view.renderStreaming();
            });
        }
        FxTestSupport.runOnFx(() -> model.add(new TranscriptEvent.Busy(false)));
        FxTestSupport.awaitFxCondition(() -> !view.rendering(), "render");
        long ms = (System.nanoTime() - t0) / 1_000_000;
        FxTestSupport.runOnFx(() -> st[0].close());
        return ms;
    }

    @Test
    void probe() throws Exception {
        FxTestSupport.bootToolkit();
        for (int i = 0; i < 3; i++) {
            run();
        }
        List<Long> times = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            times.add(run());
        }
        times.sort(null);
        System.out.println("PROBE stream_ms median=" + times.get(times.size() / 2) + " all=" + times);
    }
}
