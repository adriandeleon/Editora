package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import javafx.collections.FXCollections;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import com.editora.config.ConfigManager;
import com.editora.config.Settings;
import com.editora.editor.UiZoom;
import com.editora.perf.OffFx;
import com.editora.ui.SettingsWindow.Card;
import com.editora.ui.SettingsWindow.Category;
import com.editora.vfs.SshIdentities;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Settings → Collaboration: your name in live-collaboration sessions and the SSH key you join with; where a shared
 * session listens and the address invitations give; how long the others' name flags and the tint on what they typed
 * stay up.
 */
final class SettingsCollabPage {

    private final SettingsWindow w;
    private final ConfigManager config;

    private TextField collabNameField;
    private ComboBox<String> collabKeyCombo;
    private Spinner<Integer> collabPortSpinner;
    private TextField collabBindField;
    private TextField collabInviteField;
    private Spinner<Integer> collabFlagSpinner;
    private Spinner<Integer> collabWashSpinner;

    /** The keys found, by fingerprint → how the combo shows them; looked for off the FX thread. */
    private final java.util.Map<String, String> keyLabels = new java.util.LinkedHashMap<>();

    SettingsCollabPage(SettingsWindow w, ConfigManager config) {
        this.w = w;
        this.config = config;
    }

    @Initializer
    void buildControls() {
        collabNameField = new TextField();
        w.commitOnEnterOrBlur(collabNameField, () -> config.getSettings().getCollabName(), now -> {
            config.getSettings().setCollabName(now);
            w.apply();
        });
        collabKeyCombo = new ComboBox<>();
        collabKeyCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(@Nullable String fingerprint) {
                if (fingerprint == null || fingerprint.isEmpty()) {
                    return tr("settings.collab.key.first");
                }
                String label = keyLabels.get(fingerprint);
                return label != null ? label : fingerprint;
            }

            @Override
            public String fromString(String s) {
                return s;
            }
        });
        collabKeyCombo.valueProperty().addListener((o, was, now) -> {
            if (!w.loading && now != null) {
                config.getSettings().setCollabKey(now);
                w.apply();
            }
        });
        collabPortSpinner = IntSpinners.editable(0, 65_535, 0, 1);
        UiZoom.prefWidth(collabPortSpinner, 110);
        collabPortSpinner.setAccessibleText(tr("settings.collab.port"));
        collabPortSpinner.valueProperty().addListener((o, was, now) -> {
            if (!w.loading && now != null) {
                config.getSettings().setCollabPort(now);
                w.apply();
            }
        });
        collabBindField = new TextField();
        collabBindField.setPromptText("0.0.0.0");
        w.commitOnEnterOrBlur(collabBindField, () -> config.getSettings().getCollabBindAddress(), now -> {
            config.getSettings().setCollabBindAddress(now);
            w.apply();
        });
        collabInviteField = new TextField();
        collabInviteField.setPromptText(tr("settings.collab.invite.automatic"));
        w.commitOnEnterOrBlur(collabInviteField, () -> config.getSettings().getCollabInviteAddress(), now -> {
            config.getSettings().setCollabInviteAddress(now);
            w.apply();
        });
        collabFlagSpinner = millisSpinner(tr("settings.collab.flag"), Settings::setCollabFlagMillis);
        collabWashSpinner = millisSpinner(tr("settings.collab.wash"), Settings::setCollabWashMillis);
    }

    private Spinner<Integer> millisSpinner(String a11y, java.util.function.ObjIntConsumer<Settings> set) {
        Spinner<Integer> s = IntSpinners.editable(0, 30_000, 3_000, 250);
        UiZoom.prefWidth(s, 110);
        s.setAccessibleText(a11y);
        s.valueProperty().addListener((o, was, now) -> {
            if (!w.loading && now != null) {
                set.accept(config.getSettings(), now);
                w.apply();
            }
        });
        return s;
    }

    /** SYSTEM ▸ Collaboration. */
    VBox build() {
        VBox p = w.page(tr("settings.cat.collaboration"), tr("settings.collab.subtitle"));
        Card you = w.card(p, tr("settings.collab.section.you"));
        w.controlRow(
                you,
                Category.COLLABORATION,
                tr("settings.collab.name"),
                tr("settings.collab.name.hint"),
                collabNameField,
                "live collaboration name share join guest host who shown others");
        w.controlRow(
                you,
                Category.COLLABORATION,
                tr("settings.collab.key"),
                tr("settings.collab.key.hint"),
                collabKeyCombo,
                "live collaboration ssh key join prove identity fingerprint agent ed25519");
        Card hosting = w.card(p, tr("settings.collab.section.hosting"));
        w.controlRow(
                hosting,
                Category.COLLABORATION,
                tr("settings.collab.port"),
                tr("settings.collab.port.hint"),
                new HBox(collabPortSpinner),
                "live collaboration port listen share firewall host");
        w.controlRow(
                hosting,
                Category.COLLABORATION,
                tr("settings.collab.bind"),
                tr("settings.collab.bind.hint"),
                collabBindField,
                "live collaboration listen bind address interface loopback share host");
        w.controlRow(
                hosting,
                Category.COLLABORATION,
                tr("settings.collab.invite"),
                tr("settings.collab.invite.hint"),
                collabInviteField,
                "live collaboration invitation address vpn tailscale ip host link");
        Card presence = w.card(p, tr("settings.collab.section.presence"));
        w.controlRow(
                presence,
                Category.COLLABORATION,
                tr("settings.collab.flag"),
                tr("settings.collab.flag.hint"),
                new HBox(collabFlagSpinner),
                "live collaboration name flag caret label milliseconds others");
        w.controlRow(
                presence,
                Category.COLLABORATION,
                tr("settings.collab.wash"),
                tr("settings.collab.wash.hint"),
                new HBox(collabWashSpinner),
                "live collaboration tint wash typed text colour milliseconds others");
        // The keys are looked for when the list is opened, not when Settings opens: that asks the SSH agent, which
        // opening a settings page must not do unasked.
        collabKeyCombo.setOnShowing(e -> {
            if (!keysLooked) {
                keysLooked = true;
                findKeys();
            }
        });
        showChosenKey();
        return p;
    }

    /** Whether the keys have been looked for (the list was opened once). */
    private boolean keysLooked;

    /** Before the keys are looked for: the list holds the default and the key chosen, shown by its fingerprint. */
    private void showChosenKey() {
        if (keysLooked) {
            return;
        }
        String chosen = config.getSettings().getCollabKey();
        List<String> items = new ArrayList<>();
        items.add("");
        if (!chosen.isEmpty()) {
            items.add(chosen);
        }
        boolean prev = w.loading;
        w.loading = true;
        try {
            collabKeyCombo.setItems(FXCollections.observableArrayList(items));
            collabKeyCombo.setValue(chosen);
        } finally {
            w.loading = prev;
        }
    }

    /** Looks for the SSH keys (the agent's and ~/.ssh's) off the FX thread, then fills the combo. */
    private void findKeys() {
        OffFx.then("SettingsCollabPage.keys", SshIdentities::available, a -> {
            List<SshIdentities.Identity> keys = a.ok() && a.value() != null ? a.value() : List.of();
            keyLabels.clear();
            List<String> items = new ArrayList<>();
            items.add("");
            for (SshIdentities.Identity k : keys) {
                keyLabels.put(k.fingerprint(), k.comment() + " — " + k.fingerprint());
                items.add(k.fingerprint());
            }
            String chosen = config.getSettings().getCollabKey();
            if (!chosen.isEmpty() && !items.contains(chosen)) {
                items.add(chosen); // a key not found now: kept, shown by its fingerprint
            }
            boolean prev = w.loading;
            w.loading = true;
            try {
                collabKeyCombo.setItems(FXCollections.observableArrayList(items));
                collabKeyCombo.setValue(chosen);
            } finally {
                w.loading = prev;
            }
        });
    }

    void load(Settings s) {
        collabNameField.setText(s.getCollabName());
        collabPortSpinner.getValueFactory().setValue(s.getCollabPort());
        collabBindField.setText(s.getCollabBindAddress());
        collabInviteField.setText(s.getCollabInviteAddress());
        collabFlagSpinner.getValueFactory().setValue(s.getCollabFlagMillis());
        collabWashSpinner.getValueFactory().setValue(s.getCollabWashMillis());
        if (keysLooked) {
            collabKeyCombo.setValue(s.getCollabKey());
        } else {
            showChosenKey();
        }
    }
}
