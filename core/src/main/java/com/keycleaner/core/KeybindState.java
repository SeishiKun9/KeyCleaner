package com.keycleaner.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Persisted mod state stored in config/keycleaner.json.
 * Tracks mod-assigned keys vs user-edited keys so manual edits are never overwritten.
 */
public final class KeybindState {
    public static final String FILE_NAME = "keycleaner.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private boolean autoResolveOnStartup = true;
    private Map<String, String> managedBindings = new LinkedHashMap<>();
    private Set<String> userLockedKeys = new LinkedHashSet<>();
    private Set<String> seenKeys = new LinkedHashSet<>();

    public boolean isAutoResolveOnStartup() {
        return autoResolveOnStartup;
    }

    public void setAutoResolveOnStartup(boolean autoResolveOnStartup) {
        this.autoResolveOnStartup = autoResolveOnStartup;
    }

    public KeyCombo getManaged(String keyId) {
        String raw = managedBindings.get(keyId);
        return KeyCombo.parse(raw);
    }

    public void putManaged(String keyId, KeyCombo combo) {
        managedBindings.put(keyId, combo.serialize());
    }

    public void removeManaged(String keyId) {
        managedBindings.remove(keyId);
    }

    public Map<String, KeyCombo> allManagedCombos() {
        Map<String, KeyCombo> result = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : managedBindings.entrySet()) {
            KeyCombo parsed = KeyCombo.parse(entry.getValue());
            if (parsed != null) {
                result.put(entry.getKey(), parsed);
            }
        }
        return result;
    }

    public boolean isUserLocked(String keyId) {
        return userLockedKeys.contains(keyId);
    }

    public void markUserLocked(String keyId) {
        userLockedKeys.add(keyId);
        managedBindings.remove(keyId);
    }

    public boolean isSeen(String keyId) {
        return seenKeys.contains(keyId);
    }

    public void markSeen(String keyId) {
        seenKeys.add(keyId);
    }

    public static KeybindState load(Path configDir) throws IOException {
        Path file = configDir.resolve(FILE_NAME);
        if (!Files.exists(file)) {
            return new KeybindState();
        }
        String json = Files.readString(file, StandardCharsets.UTF_8);
        try {
            KeybindState loaded = GSON.fromJson(json, KeybindState.class);
            if (loaded == null) {
                return new KeybindState();
            }
            loaded.normalize();
            return loaded;
        } catch (JsonParseException e) {
            throw new IOException("Corrupt " + FILE_NAME + ", using defaults", e);
        }
    }

    public void save(Path configDir) throws IOException {
        normalize();
        Files.createDirectories(configDir);
        Path file = configDir.resolve(FILE_NAME);
        Files.writeString(file, GSON.toJson(this) + System.lineSeparator(), StandardCharsets.UTF_8);
    }

    private void normalize() {
        if (managedBindings == null) {
            managedBindings = new LinkedHashMap<>();
        }
        if (userLockedKeys == null) {
            userLockedKeys = new LinkedHashSet<>();
        }
        if (seenKeys == null) {
            seenKeys = new LinkedHashSet<>();
        }
    }
}
