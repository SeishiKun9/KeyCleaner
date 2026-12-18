package com.keycleaner.core;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Orchestrates loading persisted state, restoring address/world-matched profiles,
 * resolving keybind conflicts, applying changes, and saving state to disk.
 */
public final class KeyCleanerService {
    private KeyCleanerService() {}

    public static ConflictResolver.ResolutionResult runOnStartup(KeybindPlatform platform) {
        KeybindState state = loadStateSafe(platform);
        String startupProfile = state.getLastProfile();

        Map<String, KeyCombo> restoreSource = resolveRestoreSource(state, startupProfile, true);
        int restored = restoreFromMap(platform, restoreSource);
        if (restored > 0) {
            platform.logInfo("[KeyCleaner] Restored " + restored + " saved keybind(s) for profile '" + startupProfile + "'.");
        }

        ConflictResolver.ResolutionResult result = new ConflictResolver.ResolutionResult(Collections.emptyList(), 0);
        if (state.isAutoResolveOnStartup()) {
            List<KeyEntry> entries = platform.readAllBindings();
            result = ConflictResolver.resolve(entries, state, platform.supportsModifierCombos());
            if (!result.assignments().isEmpty()) {
                platform.applyAssignments(result.assignments());
                platform.logInfo("[KeyCleaner] Resolved " + result.assignments().size() + " keybind conflict(s).");
            }
        }

        List<KeyEntry> finalEntries = platform.readAllBindings();
        state.putProfileBindings(startupProfile, finalEntries);
        if (!state.hasProfile(ProfileKey.GLOBAL)) {
            state.putProfileBindings(ProfileKey.GLOBAL, finalEntries);
        }
        saveStateSafe(platform, state);
        return result;
    }

    public static ConflictResolver.ResolutionResult runManually(KeybindPlatform platform) {
        return runManually(platform, ProfileKey.GLOBAL);
    }

    public static ConflictResolver.ResolutionResult runManually(KeybindPlatform platform, String profileId) {
        String targetProfile = normalizeProfile(profileId);
        KeybindState state = loadStateSafe(platform);
        List<KeyEntry> entries = platform.readAllBindings();
        ConflictResolver.ResolutionResult result = ConflictResolver.resolve(
                entries, state, platform.supportsModifierCombos());

        if (!result.assignments().isEmpty()) {
            platform.applyAssignments(result.assignments());
            platform.logInfo("[KeyCleaner] Resolved " + result.assignments().size() + " keybind conflict(s).");
        } else {
            platform.logInfo("[KeyCleaner] No movable keybind conflicts found.");
        }

        List<KeyEntry> updatedEntries = platform.readAllBindings();
        state.putProfileBindings(targetProfile, updatedEntries);
        if (!state.hasProfile(ProfileKey.GLOBAL)) {
            state.putProfileBindings(ProfileKey.GLOBAL, updatedEntries);
        }
        state.setLastProfile(targetProfile);
        saveStateSafe(platform, state);
        return result;
    }

    public static int unbindNonVanilla(KeybindPlatform platform) {
        return unbindNonVanilla(platform, ProfileKey.GLOBAL);
    }

    public static int unbindNonVanilla(KeybindPlatform platform, String profileId) {
        String targetProfile = normalizeProfile(profileId);
        KeybindState state = loadStateSafe(platform);
        List<KeyEntry> entries = platform.readAllBindings();
        List<ConflictResolver.Assignment> assignments = ConflictResolver.unbindNonVanilla(entries, state);

        if (!assignments.isEmpty()) {
            platform.applyAssignments(assignments);
            platform.logInfo("[KeyCleaner] Unbound " + assignments.size() + " non-vanilla keybind(s).");
        } else {
            platform.logInfo("[KeyCleaner] All non-vanilla keybinds are already unbound.");
        }

        List<KeyEntry> updatedEntries = platform.readAllBindings();
        state.putProfileBindings(targetProfile, updatedEntries);
        if (!state.hasProfile(ProfileKey.GLOBAL)) {
            state.putProfileBindings(ProfileKey.GLOBAL, updatedEntries);
        }
        state.setLastProfile(targetProfile);
        saveStateSafe(platform, state);
        return assignments.size();
    }

    /**
     * Restores the saved keybind profile matching this server address or singleplayer world
     * (falling back to the global profile on first visit) and resolves any newly added mods.
     */
    public static int onEnterProfile(KeybindPlatform platform, String profileId) {
        String targetProfile = normalizeProfile(profileId);
        KeybindState state = loadStateSafe(platform);

        Map<String, KeyCombo> restoreSource = resolveRestoreSource(state, targetProfile, false);
        int restored = restoreFromMap(platform, restoreSource);
        if (restored > 0) {
            platform.logInfo("[KeyCleaner] Loaded " + restored + " saved keybind(s) for '" + targetProfile + "'.");
        }

        if (state.isAutoResolveOnStartup()) {
            List<KeyEntry> entries = platform.readAllBindings();
            ConflictResolver.ResolutionResult result = ConflictResolver.resolve(
                    entries, state, platform.supportsModifierCombos());
            if (!result.assignments().isEmpty()) {
                platform.applyAssignments(result.assignments());
                platform.logInfo("[KeyCleaner] Resolved " + result.assignments().size()
                        + " new keybind conflict(s) for '" + targetProfile + "'.");
            }
        }

        List<KeyEntry> finalEntries = platform.readAllBindings();
        state.putProfileBindings(targetProfile, finalEntries);
        if (!state.hasProfile(ProfileKey.GLOBAL)) {
            state.putProfileBindings(ProfileKey.GLOBAL, finalEntries);
        }
        state.setLastProfile(targetProfile);
        saveStateSafe(platform, state);
        return restored;
    }

    /**
     * Persists the active profile's current live keybinds before leaving a world/server
     * or after closing the Key Binds screen, without resetting any live bindings.
     */
    public static void syncCurrentProfile(KeybindPlatform platform, String profileId) {
        String targetProfile = normalizeProfile(profileId);
        KeybindState state = loadStateSafe(platform);
        Map<String, KeyCombo> previous = state.getProfileBindings(targetProfile);
        List<KeyEntry> entries = platform.readAllBindings();

        for (KeyEntry entry : entries) {
            state.markSeen(entry.id());
            if (entry.vanilla()) {
                continue;
            }
            KeyCombo prev = previous.get(entry.id());
            if (prev != null && !prev.equals(entry.current())) {
                if (entry.current().equals(entry.defaultCombo()) && !entry.defaultCombo().isUnbound()) {
                    state.clearTrackingForReset(entry.id());
                } else {
                    state.markUserLocked(entry.id());
                }
            }
        }

        state.putProfileBindings(targetProfile, entries);
        if (!state.hasProfile(ProfileKey.GLOBAL)) {
            state.putProfileBindings(ProfileKey.GLOBAL, entries);
        }
        state.setLastProfile(targetProfile);
        platform.saveOptions();
        saveStateSafe(platform, state);
    }

    /**
     * Protects the departing profile when leaving a world/server: if disconnect reset any
     * bindings, restores them from the saved profile instead of overwriting saved state,
     * and persists lastProfile + options.txt to disk.
     */
    public static int onLeaveProfile(KeybindPlatform platform, String profileId) {
        String targetProfile = normalizeProfile(profileId);
        KeybindState state = loadStateSafe(platform);
        int restored = 0;

        if (state.hasProfile(targetProfile)) {
            restored = restoreFromMap(platform, state.getProfileBindings(targetProfile));
            if (restored > 0) {
                platform.logInfo("[KeyCleaner] Restored " + restored + " keybind(s) after leaving '" + targetProfile + "'.");
            }
        } else {
            List<KeyEntry> entries = platform.readAllBindings();
            state.putProfileBindings(targetProfile, entries);
            if (!state.hasProfile(ProfileKey.GLOBAL)) {
                state.putProfileBindings(ProfileKey.GLOBAL, entries);
            }
        }

        state.setLastProfile(targetProfile);
        platform.saveOptions();
        saveStateSafe(platform, state);
        return restored;
    }

    public static KeybindState loadStateSafe(KeybindPlatform platform) {
        try {
            return KeybindState.load(platform.getConfigDir());
        } catch (IOException e) {
            platform.logWarn("[KeyCleaner] Failed to load state file; starting fresh", e);
            return new KeybindState();
        }
    }

    private static Map<String, KeyCombo> resolveRestoreSource(
            KeybindState state,
            String profileId,
            boolean includeLegacyManagedFallback
    ) {
        if (state.hasProfile(profileId)) {
            return state.getProfileBindings(profileId);
        }
        if (state.hasProfile(ProfileKey.GLOBAL)) {
            return state.getProfileBindings(ProfileKey.GLOBAL);
        }
        if (includeLegacyManagedFallback) {
            return state.allManagedCombos();
        }
        return Collections.emptyMap();
    }

    private static int restoreFromMap(KeybindPlatform platform, Map<String, KeyCombo> saved) {
        if (saved.isEmpty()) {
            return 0;
        }
        boolean allowModifiers = platform.supportsModifierCombos();
        List<KeyEntry> entries = platform.readAllBindings();
        Map<String, KeyEntry> uniqueById = new LinkedHashMap<>(entries.size());
        for (KeyEntry entry : entries) {
            uniqueById.putIfAbsent(entry.id(), entry);
        }

        List<ConflictResolver.Assignment> restores = new ArrayList<>();
        for (KeyEntry entry : uniqueById.values()) {
            KeyCombo desired = saved.get(entry.id());
            if (desired == null) {
                continue;
            }
            if (!allowModifiers && desired.modifier() != KeyModifierKind.NONE) {
                continue;
            }
            if (!entry.current().equals(desired)) {
                restores.add(new ConflictResolver.Assignment(entry.id(), entry.current(), desired));
            }
        }

        if (!restores.isEmpty()) {
            platform.applyAssignments(restores);
        }
        return restores.size();
    }

    private static void saveStateSafe(KeybindPlatform platform, KeybindState state) {
        try {
            state.save(platform.getConfigDir());
        } catch (IOException e) {
            platform.logWarn("[KeyCleaner] Failed to save state file", e);
        }
    }

    private static String normalizeProfile(String profileId) {
        return (profileId == null || profileId.isBlank()) ? ProfileKey.GLOBAL : profileId.trim();
    }
}
