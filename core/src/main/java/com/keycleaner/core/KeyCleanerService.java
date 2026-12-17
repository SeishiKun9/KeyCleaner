package com.keycleaner.core;

import java.io.IOException;
import java.util.Collections;
import java.util.List;

/**
 * Orchestrates loading persisted state, resolving keybind conflicts, applying changes, and saving state.
 */
public final class KeyCleanerService {
    private KeyCleanerService() {}

    public static ConflictResolver.ResolutionResult runOnStartup(KeybindPlatform platform) {
        return run(platform, false);
    }

    public static ConflictResolver.ResolutionResult runManually(KeybindPlatform platform) {
        return run(platform, true);
    }

    public static int unbindNonVanilla(KeybindPlatform platform) {
        KeybindState state = loadStateSafe(platform);
        List<KeyEntry> entries = platform.readAllBindings();
        List<ConflictResolver.Assignment> assignments = ConflictResolver.unbindNonVanilla(entries, state);

        if (!assignments.isEmpty()) {
            platform.applyAssignments(assignments);
            platform.logInfo("[KeyCleaner] Unbound " + assignments.size() + " non-vanilla keybind(s).");
        } else {
            platform.logInfo("[KeyCleaner] All non-vanilla keybinds are already unbound.");
        }

        try {
            state.save(platform.getConfigDir());
        } catch (IOException e) {
            platform.logWarn("[KeyCleaner] Failed to save state file", e);
        }

        return assignments.size();
    }

    private static ConflictResolver.ResolutionResult run(KeybindPlatform platform, boolean manual) {
        KeybindState state = loadStateSafe(platform);
        if (!manual && !state.isAutoResolveOnStartup()) {
            return new ConflictResolver.ResolutionResult(Collections.emptyList(), 0);
        }

        List<KeyEntry> entries = platform.readAllBindings();
        ConflictResolver.ResolutionResult result = ConflictResolver.resolve(
                entries, state, platform.supportsModifierCombos());

        if (!result.assignments().isEmpty()) {
            platform.applyAssignments(result.assignments());
            platform.logInfo("[KeyCleaner] Resolved " + result.assignments().size() + " keybind conflict(s).");
        } else if (manual) {
            platform.logInfo("[KeyCleaner] No movable keybind conflicts found.");
        }

        try {
            state.save(platform.getConfigDir());
        } catch (IOException e) {
            platform.logWarn("[KeyCleaner] Failed to save state file", e);
        }

        return result;
    }

    public static KeybindState loadStateSafe(KeybindPlatform platform) {
        try {
            return KeybindState.load(platform.getConfigDir());
        } catch (IOException e) {
            platform.logWarn("[KeyCleaner] Failed to load state file; starting fresh", e);
            return new KeybindState();
        }
    }
}
