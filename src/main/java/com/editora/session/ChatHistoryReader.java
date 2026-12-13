package com.editora.session;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * Reads chats' {@link ChatHistory} from their transcript logs and keeps each, so the History pane asks again at no cost
 * (docs/ade-history.md, "Reading"). A log only grows ({@link TranscriptLog}: appends only), so a log read before is read
 * on from the byte where the last read stopped: a turn's end costs its own lines, not the chat's. A log that got
 * shorter (written again from its start) or went away is read from its start. A line not ended yet (a write under way)
 * is left for the next read.
 *
 * <p>Touches the disk: off the FX thread. Its methods are synchronized, so two reads of the same log do not interleave.
 */
public final class ChatHistoryReader {

    /** Where one log's reading stopped, and what it read up to there. */
    private static final class Read {
        long offset;
        ChatHistory history = new ChatHistory();
    }

    private final Map<Path, Read> reads = new HashMap<>();

    /** The history of the log {@code file} now: empty when there is no log. Off the FX thread. */
    public synchronized ChatHistory.Snapshot read(Path file) throws IOException {
        Read r = reads.computeIfAbsent(file, f -> new Read());
        long size;
        try {
            size = Files.size(file);
        } catch (NoSuchFileException e) {
            reads.remove(file);
            return ChatHistory.Snapshot.EMPTY;
        }
        if (size < r.offset) {
            r.offset = 0; // written again from its start
            r.history = new ChatHistory();
        }
        if (size > r.offset) {
            readOn(file, r, TranscriptImageStore.folderOf(file));
        }
        return r.history.snapshot();
    }

    /** Lets go of every log's reading but {@code files}' (the chats listed now). */
    public synchronized void retain(Set<Path> files) {
        reads.keySet().retainAll(files);
    }

    /** How many logs' readings it keeps (tests). */
    synchronized int kept() {
        return reads.size();
    }

    /** Where {@code file}'s reading stopped, or -1 when it keeps none (tests). */
    synchronized long offset(Path file) {
        Read r = reads.get(file);
        return r == null ? -1 : r.offset;
    }

    private static void readOn(Path file, Read r, @Nullable Path images) throws IOException {
        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.READ);
                InputStream in = Channels.newInputStream(channel.position(r.offset))) {
            byte[] chunk = new byte[CHUNK];
            ByteArrayOutputStream line = new ByteArrayOutputStream(512);
            long consumed = r.offset;
            long at = r.offset;
            for (int n; (n = in.read(chunk)) > 0; ) {
                int start = 0;
                for (int i = 0; i < n; i++) {
                    if (chunk[i] != '\n') {
                        continue;
                    }
                    line.write(chunk, start, i - start);
                    start = i + 1;
                    consumed = at + start;
                    add(r.history, line.toString(StandardCharsets.UTF_8), images);
                    line.reset();
                }
                line.write(chunk, start, n - start);
                at += n;
            }
            r.offset = consumed; // a line with no end yet is read again next time, whole
        }
    }

    /** Bytes read at a time. */
    private static final int CHUNK = 64 * 1024;

    private static void add(ChatHistory history, String text, @Nullable Path images) {
        if (!text.isBlank()) {
            Object shown = TranscriptLog.parse(text, images);
            if (shown != null) {
                history.add(shown);
            }
        }
    }
}
