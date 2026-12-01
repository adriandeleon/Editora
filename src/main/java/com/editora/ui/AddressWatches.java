package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import com.editora.dap.DapManager;
import com.editora.dap.DapModels;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Data breakpoints on memory addresses of {@link DebugCoordinator}: the program stops when bytes at an address are
 * written, as Visual Studio's "New Data Breakpoint" and VS Code's data breakpoints on an address do. The adapter must
 * watch addresses ({@code supportsDataBreakpointBytes}, DAP 1.66: CodeLLDB and netcoredbg); Editora asks it for the
 * address's {@code dataId} ({@code dataBreakpointInfo} with {@code asAddress} and {@code bytes}) and sends it with the
 * field watchpoints in the one {@code setDataBreakpoints}.
 *
 * <p>They belong to the session shown, like instruction breakpoints: an address is that process's (and moves from run
 * to run with address-space randomisation), so they are not stored in {@code breakpoints.json} nor sent to the next
 * run. The Breakpoints list shows them; Remove takes one off.
 */
final class AddressWatches {

    /** The command (and the Memory view's row) that adds one. */
    static final String COMMAND = "debug.addDataBreakpointAtAddress";

    /** The bytes the size prompt offers: a 32-bit value, the commonest thing watched. */
    static final int DEFAULT_BYTES = 4;

    /** The most bytes asked for at once: past what any debugger's hardware watchpoints cover. */
    static final int MAX_BYTES = 1 << 16;

    private final DebugCoordinator d;

    /** The {@code dataId}s of the watches the adapter did not set, of the last answer. */
    private List<String> notSet = List.of();

    AddressWatches(DebugCoordinator d) {
        this.d = d;
    }

    /** Gives {@code view} its Add Data Breakpoint… row, on the selected row's first byte. */
    void install(DebugMemoryView view) {
        view.setOnWatch(this::add, () -> d.dap().supportsDataBreakpointBytes());
    }

    /** Whether the shown session can have one now: it is suspended and its adapter watches addresses. */
    boolean available() {
        DapManager dap = d.dap();
        return dap.state() == DapManager.State.SUSPENDED && dap.supportsDataBreakpointBytes();
    }

    /**
     * Asks for the address (starting from {@code address}) and how many bytes, then for the adapter's {@code dataId},
     * and adds the watch: it stops on a write where the adapter offers that, else on the first access it offers.
     */
    void add(@Nullable String address) {
        if (!available()) {
            d.host.setStatus(tr("status.debug.noAddressWatch"));
            return;
        }
        d.host.promptText(
                tr("debug.addressWatch.title"),
                tr("debug.addressWatch.addressLabel"),
                address == null ? "" : address,
                typed -> {
                    if (typed == null || typed.isBlank()) {
                        return;
                    }
                    String at = typed.strip();
                    if (DebugDisassemblyView.parseAddress(at) == null) {
                        d.host.setStatus(tr("status.debug.addressWatchBadAddress", at));
                        return;
                    }
                    d.host.promptText(
                            tr("debug.addressWatch.title"),
                            tr("debug.addressWatch.bytesLabel", at),
                            String.valueOf(DEFAULT_BYTES),
                            size -> {
                                if (size == null || size.isBlank()) {
                                    return;
                                }
                                int bytes = bytes(size);
                                if (bytes <= 0) {
                                    d.host.setStatus(tr("status.debug.addressWatchBadBytes", size.strip(), MAX_BYTES));
                                    return;
                                }
                                ask(at, bytes);
                            });
                });
    }

    /** The byte count typed, from 1 to {@link #MAX_BYTES} (decimal or {@code 0x…}); 0 when it is none of them. Pure. */
    static int bytes(String typed) {
        Long n = DebugDisassemblyView.parseAddress(typed);
        return n == null || n < 1 || n > MAX_BYTES ? 0 : n.intValue();
    }

    /** Asks the adapter what {@code bytes} bytes at {@code address} would be watched as, then adds the watch. */
    private void ask(String address, int bytes) {
        if (!available()) {
            d.host.setStatus(tr("status.debug.noAddressWatch"));
            return;
        }
        d.dap()
                .addressWatchInfo(
                        address,
                        bytes,
                        target -> {
                            if (target.dataId().isBlank()) {
                                d.host.setStatus(
                                        target.description().isBlank()
                                                ? tr("status.debug.addressNotWatchable", address)
                                                : tr(
                                                        "status.debug.addressNotWatchableWhy",
                                                        address,
                                                        target.description()));
                                return;
                            }
                            DapModels.AddressWatch watch = new DapModels.AddressWatch(
                                    address,
                                    bytes,
                                    access(target.accessTypes()),
                                    target.dataId(),
                                    target.description());
                            if (d.dap().addressWatches().stream()
                                    .anyMatch(w -> w.dataId().equals(watch.dataId()))) {
                                d.host.setStatus(tr("status.debug.addressWatchExists", bytes, address));
                                return;
                            }
                            List<DapModels.AddressWatch> all =
                                    new ArrayList<>(d.dap().addressWatches());
                            all.add(watch);
                            send(all, watch);
                        },
                        why -> d.host.setStatus(tr("status.debug.addressWatchFailed", why)));
    }

    /** The access a new watch stops on: a write where {@code offered} has it (or says nothing), else its first. Pure. */
    static String access(List<String> offered) {
        if (offered.isEmpty() || offered.contains("write")) {
            return "write";
        }
        return offered.getFirst();
    }

    /** Sets the session's watches to {@code all}; {@code added} (null: none) is reported on the status line. */
    private void send(List<DapModels.AddressWatch> all, DapModels.@Nullable AddressWatch added) {
        d.dap()
                .setAddressWatches(
                        all,
                        results -> {
                            notSet = results.stream()
                                    .filter(r -> !r.verified())
                                    .map(r -> r.watch().dataId())
                                    .toList();
                            if (added == null) {
                                return;
                            }
                            DapModels.AddressWatchStatus mine = results.stream()
                                    .filter(r -> r.watch().dataId().equals(added.dataId()))
                                    .findFirst()
                                    .orElse(null);
                            d.host.setStatus(
                                    mine == null || mine.verified()
                                            ? tr("status.debug.addressWatchAdded", added.bytes(), added.address())
                                            : tr("status.debug.addressWatchNotSet", added.address(), mine.message()));
                        },
                        why -> d.host.setStatus(tr("status.debug.addressWatchFailed", why)));
    }

    /** The shown session's watches, for the Breakpoints list. */
    List<DapModels.AddressWatch> listed() {
        return d.dap().addressWatches();
    }

    /** Whether the adapter did not set {@code watch} when it was last sent. */
    boolean isNotSet(DapModels.AddressWatch watch) {
        return notSet.contains(watch.dataId());
    }

    /** Takes {@code watch} off (the Breakpoints list's Remove). */
    void remove(DapModels.AddressWatch watch) {
        List<DapModels.AddressWatch> now = d.dap().addressWatches();
        if (!now.contains(watch)) {
            return;
        }
        List<DapModels.AddressWatch> rest = new ArrayList<>(now);
        rest.remove(watch);
        send(rest, null);
    }

    /** Shows the Memory view at {@code watch}'s address (the Breakpoints list's Enter). */
    void reveal(DapModels.AddressWatch watch) {
        d.lowLevel.showLowLevelView(DebugPanel.AREA_MEMORY);
        if (d.s().panel != null) {
            d.s().panel.memoryView().setAddressText(watch.address());
        }
        d.lowLevel.memoryGo(watch.address());
    }
}
