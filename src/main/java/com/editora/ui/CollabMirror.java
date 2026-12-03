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
            Stage stage = windows.newWindow();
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
        endpoint.join(name, link.a());
        mc.setStatus(Messages.tr("collab.mirror.started", source.title(), name));
    }
}
