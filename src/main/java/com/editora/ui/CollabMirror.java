package com.editora.ui;

import javafx.application.Platform;
import javafx.stage.Stage;

import com.editora.collab.HostEndpoint;
import com.editora.collab.InMemoryLink;
import com.editora.editor.EditorBuffer;
import com.editora.editor.collab.BufferCollab;
import com.editora.i18n.Messages;
import org.jspecify.annotations.Nullable;

/**
 * Collaborate: Mirror into New Window — live collaboration with nobody else: the active buffer is shared, and a
 * new window gets a guest's copy of it, joined through an {@link InMemoryLink} instead of the network. Typing in
 * either shows in the other at once, with the other's caret and name; Undo in each takes back only its own edits.
 *
 * <p>It is the test bed for the session layer until the network transport exists (phase 3 of the plan), and a way
 * to see what a session looks like. Every message still goes through the wire format.
 */
final class CollabMirror {

    private CollabMirror() {}

    /**
     * The guest's copy was reloaded from the host while edits made in it had not reached the host: a diff of the
     * shared document now against the copy as it was, so they can be seen and taken back.
     */
    static void showUnsent(MainController window, String title, String now, String yours) {
        String name = Messages.tr("collab.lost.title", title);
        window.diffCoordinator.openDiff(
                name,
                Messages.tr("collab.lost.now"),
                Messages.tr("collab.lost.yours"),
                title,
                title,
                onText -> onText.accept(DiffCoordinator.DiffContent.text(now)),
                onText -> onText.accept(DiffCoordinator.DiffContent.text(yours)),
                DiffViewerPane.EditableSide.NONE,
                null);
        window.setStatus(Messages.tr("collab.lost.status", title));
    }

    static void open(MainController mc, @Nullable WindowManager windows) {
        EditorBuffer source = mc.activeBuffer();
        if (source == null) {
            mc.setStatus(Messages.tr("collab.mirror.noBuffer"));
            return;
        }
        BufferCollab host = BufferCollab.of(source);
        if (host == null) {
            String reason = BufferCollab.cannotShare(source);
            if (reason != null) {
                mc.setStatus(Messages.tr(reason));
                return;
            }
            String doc = source.getPath() != null ? source.getPath().toString() : source.title();
            host = BufferCollab.host(source, doc, Messages.tr("collab.mirror.hostName"), System::currentTimeMillis);
            host.onEnded(() -> mc.setStatus(Messages.tr("collab.mirror.stopped", source.title())));
        }
        HostEndpoint endpoint = host.hostEndpoint();
        if (endpoint == null) {
            mc.setStatus(Messages.tr("collab.mirror.isGuest"));
            return;
        }

        MainController target = mc;
        if (windows != null) {
            Stage stage = windows.newTransientWindow(); // never restored: it lives as long as the session
            MainController other = windows.controllerOf(stage);
            if (other != null) {
                target = other;
            }
        }
        String name = Messages.tr("collab.mirror.guestName", endpoint.guests().size() + 1);
        EditorBuffer copy = new EditorBuffer();
        copy.setLanguageOverride(source.getLanguage());
        target.addBuffer(copy);
        copy.setDisplayName(Messages.tr("collab.mirror.tabTitle", source.title()));
        InMemoryLink.Pair link = InMemoryLink.pair(Platform::runLater);
        BufferCollab guest = BufferCollab.guest(copy, endpoint.doc(), name, link.b(), System::currentTimeMillis);
        MainController guestWindow = target;
        guest.onEnded(() -> {
            if (!copy.isDisposed()) {
                guestWindow.setStatus(Messages.tr("collab.mirror.ended"));
            }
        });
        guest.onUnsentEditsLost((now, yours) -> showUnsent(guestWindow, source.title(), now, yours));
        endpoint.join(name, link.a());
        mc.setStatus(Messages.tr("collab.mirror.started", source.title(), name));
    }
}
