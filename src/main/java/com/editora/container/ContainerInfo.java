package com.editora.container;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;

/**
 * What {@code docker inspect} / {@code podman inspect} says about a container, as far as running commands in
 * it goes: its name, whether it runs, its bind mounts, and the user a dev container's tools run as.
 *
 * @param user the user to run commands as: a dev container's {@code remoteUser} (from its
 *     {@code devcontainer.metadata} label), else the image's own ({@code Config.User}), else "" for the
 *     container's default
 */
public record ContainerInfo(
        String id, String name, boolean running, ContainerMounts mounts, String user, Map<String, String> labels) {

    /** The label the Dev Containers CLI and VS Code put on a container: the folder it was started for. */
    public static final String LOCAL_FOLDER_LABEL = "devcontainer.local_folder";

    /** The label holding the dev container's merged configuration, a JSON array. */
    public static final String METADATA_LABEL = "devcontainer.metadata";

    /** Jackson, as for every other JSON Editora reads itself; Gson is left to the LSP and DAP payloads LSP4J hands over. */
    private static final ObjectMapper JSON = new ObjectMapper();

    /** Parses {@code inspect} output (a JSON array of one object); null when it is not one. Pure. */
    public static @Nullable ContainerInfo parse(String json) {
        try {
            JsonNode root = JSON.readTree(json == null ? "" : json.strip());
            JsonNode c = root != null && root.isArray() && !root.isEmpty()
                    ? root.get(0)
                    : root != null && root.isObject() ? root : null;
            if (c == null || !c.isObject()) {
                return null;
            }
            String id = string(c, "Id");
            String name = string(c, "Name").replaceFirst("^/", "");
            JsonNode state = object(c, "State");
            boolean running = state != null && state.path("Running").asBoolean(false);
            JsonNode config = object(c, "Config");
            Map<String, String> labels = new LinkedHashMap<>();
            JsonNode l = config == null ? null : object(config, "Labels");
            if (l != null) {
                l.properties()
                        .forEach(e -> labels.put(
                                e.getKey(),
                                e.getValue().isNull() ? "" : e.getValue().asText()));
            }
            List<ContainerMounts.Mount> mounts = new ArrayList<>();
            for (JsonNode mount : c.path("Mounts")) {
                if (mount.isObject()
                        && "bind".equals(string(mount, "Type"))
                        && !string(mount, "Source").isEmpty()
                        && string(mount, "Destination").startsWith("/")) {
                    mounts.add(
                            new ContainerMounts.Mount(Path.of(string(mount, "Source")), string(mount, "Destination")));
                }
            }
            String user = remoteUser(labels.get(METADATA_LABEL));
            if (user.isEmpty() && config != null) {
                user = string(config, "User");
            }
            return new ContainerInfo(
                    id, name.isEmpty() ? id : name, running, new ContainerMounts(mounts), user, Map.copyOf(labels));
        } catch (JsonProcessingException | RuntimeException notInspectOutput) {
            return null;
        }
    }

    /**
     * The {@code remoteUser} (else {@code containerUser}) a dev container's tools run as: the last entry of its
     * metadata array that names one wins, as the Dev Containers CLI merges them. "" when none does. Pure.
     */
    static String remoteUser(@Nullable String metadata) {
        if (metadata == null || metadata.isBlank()) {
            return "";
        }
        try {
            JsonNode parsed = JSON.readTree(metadata);
            List<JsonNode> entries = new ArrayList<>();
            if (parsed != null && parsed.isArray()) {
                parsed.forEach(entries::add);
            } else if (parsed != null && parsed.isObject()) {
                entries.add(parsed);
            }
            String user = "";
            for (JsonNode o : entries) {
                if (!o.isObject()) {
                    continue;
                }
                if (o.has("remoteUser")) {
                    user = o.get("remoteUser").asText();
                } else if (o.has("containerUser") && user.isEmpty()) {
                    user = o.get("containerUser").asText();
                }
            }
            return user;
        } catch (JsonProcessingException | RuntimeException notJson) {
            return "";
        }
    }

    private static String string(JsonNode o, String key) {
        JsonNode v = o.get(key);
        return v == null || v.isNull() ? "" : v.asText();
    }

    private static @Nullable JsonNode object(JsonNode o, String key) {
        JsonNode v = o.get(key);
        return v != null && v.isObject() ? v : null;
    }
}
