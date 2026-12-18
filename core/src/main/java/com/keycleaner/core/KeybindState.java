package com.keycleaner.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Persisted mod state stored in config/keycleaner.json.
 * Tracks mod-assigned keys, user-edited keys, and per-server/world keybind profiles
 * so bindings never reset when leaving a world/server or restarting Minecraft.
 */
public final class KeybindState {
    public static final String FILE_NAME = "keycleaner.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private boolean autoResolveOnStartup = true;
    private String lastProfile = ProfileKey.GLOBAL;
    private Map<String, String> managedBindings = new LinkedHashMap<>();
    private Set<String> userLockedKeys = new LinkedHashSet<>();
    private Set<String> seenKeys = new LinkedHashSet<>();
    private Map<String, Map<String, String>> savedProfiles = new LinkedHashMap<>();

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

    public boolean removeManaged(String keyId) {
        return managedBindings.remove(keyId) != null;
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

    public boolean markUserLocked(String keyId) {
        boolean added = userLockedKeys.add(keyId);
        boolean removed = managedBindings.remove(keyId) != null;
        return added || removed;
    }

    public boolean clearTrackingForReset(String keyId) {
        boolean unlocked = userLockedKeys.remove(keyId);
        boolean unmanaged = managedBindings.remove(keyId) != null;
        return unlocked || unmanaged;
    }

    public boolean isSeen(String keyId) {
        return seenKeys.contains(keyId);
    }

    public void markSeen(String keyId) {
        seenKeys.add(keyId);
    }

    public String getLastProfile() {
        return (lastProfile == null || lastProfile.isBlank()) ? ProfileKey.GLOBAL : lastProfile;
    }

    public void setLastProfile(String profileId) {
        this.lastProfile = normalizeProfileId(profileId);
    }

    public boolean hasProfile(String profileId) {
        Map<String, String> map = savedProfiles.get(normalizeProfileId(profileId));
        return map != null && !map.isEmpty();
    }

    public Map<String, KeyCombo> getProfileBindings(String profileId) {
        Map<String, String> raw = savedProfiles.get(normalizeProfileId(profileId));
        Map<String, KeyCombo> result = new LinkedHashMap<>();
        if (raw == null || raw.isEmpty()) {
            return result;
        }
        for (Map.Entry<String, String> entry : raw.entrySet()) {
            KeyCombo parsed = KeyCombo.parse(entry.getValue());
            if (parsed != null) {
                result.put(entry.getKey(), parsed);
            }
        }
        return result;
    }

    public void putProfileBindings(String profileId, List<KeyEntry> entries) {
        String key = normalizeProfileId(profileId);
        Map<String, String> map = savedProfiles.computeIfAbsent(key, ignored -> new LinkedHashMap<>());
        for (KeyEntry entry : entries) {
            map.put(entry.id(), entry.current().serialize());
        }
    }

    public boolean putProfileBinding(String profileId, String keyId, KeyCombo combo) {
        if (keyId == null || combo == null) {
            return false;
        }
        String key = normalizeProfileId(profileId);
        Map<String, String> map = savedProfiles.computeIfAbsent(key, ignored -> new LinkedHashMap<>());
        String serialized = combo.serialize();
        return !serialized.equals(map.put(keyId, serialized));
    }

    private static String normalizeProfileId(String profileId) {
        return (profileId == null || profileId.isBlank()) ? ProfileKey.GLOBAL : profileId.trim();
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
        Path tmp = configDir.resolve(FILE_NAME + ".tmp");
        Files.writeString(tmp, GSON.toJson(this) + System.lineSeparator(), StandardCharsets.UTF_8);
        try {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private void normalize() {
        if (lastProfile == null || lastProfile.isBlank()) {
            lastProfile = ProfileKey.GLOBAL;
        }
        if (managedBindings == null) {
            managedBindings = new LinkedHashMap<>();
        }
        if (userLockedKeys == null) {
            userLockedKeys = new LinkedHashSet<>();
        }
        if (seenKeys == null) {
            seenKeys = new LinkedHashSet<>();
        }
        if (savedProfiles == null) {
            savedProfiles = new LinkedHashMap<>();
        } else {
            savedProfiles.entrySet().removeIf(e -> e.getKey() == null || e.getValue() == null);
        }
    }
}
