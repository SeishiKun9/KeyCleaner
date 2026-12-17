package com.keycleaner.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Resolves colliding keybinds across mixed mods while preserving vanilla and user-edited keys.
 */
public final class ConflictResolver {

    public record Assignment(String keyId, KeyCombo previous, KeyCombo assigned) {}

    public record ResolutionResult(List<Assignment> assignments, int protectedConflicts) {}

    private ConflictResolver() {}

    public static ResolutionResult resolve(List<KeyEntry> entries, KeybindState state) {
        return resolve(entries, state, true);
    }

    public static ResolutionResult resolve(
            List<KeyEntry> entries,
            KeybindState state,
            boolean allowModifiers
    ) {
        // Deduplicate by key ID so misbehaving mods registering duplicate IDs don't conflict with themselves.
        Map<String, KeyEntry> uniqueById = new LinkedHashMap<>(entries.size());
        for (KeyEntry entry : entries) {
            uniqueById.putIfAbsent(entry.id(), entry);
        }
        List<KeyEntry> deduped = new ArrayList<>(uniqueById.values());

        for (KeyEntry entry : deduped) {
            if (entry.vanilla()) {
                continue;
            }
            KeyCombo managed = state.getManaged(entry.id());
            if (managed != null) {
                if (!entry.current().equals(managed)) {
                    if (entry.current().equals(entry.defaultCombo())) {
                        // Reset back to default (e.g. Reset All): unmanage instead of falsely locking.
                        state.removeManaged(entry.id());
                    } else {
                        state.markUserLocked(entry.id());
                    }
                }
            } else if (state.isUserLocked(entry.id())
                    && entry.current().equals(entry.defaultCombo())
                    && !entry.defaultCombo().isUnbound()) {
                // Key was reset back to its non-unbound default (e.g. Reset All after /keycleaner unbind).
                state.clearTrackingForReset(entry.id());
            } else if (!state.isUserLocked(entry.id())
                    && !entry.current().equals(entry.defaultCombo())) {
                state.markUserLocked(entry.id());
            }
        }

        List<KeyEntry> ordered = new ArrayList<>(deduped);
        ordered.sort(Comparator
                .comparingInt((KeyEntry e) -> priorityRank(e, state))
                .thenComparing(KeyEntry::category)
                .thenComparing(KeyEntry::id));

        List<KeyPool.OccupiedSlot> occupied = new ArrayList<>(ordered.size());
        List<Assignment> assignments = new ArrayList<>();
        int protectedConflicts = 0;

        for (KeyEntry entry : ordered) {
            KeyCombo current = entry.current();
            if (current.isUnbound()) {
                continue;
            }

            if (KeyPool.isFree(current, entry.scope(), occupied)) {
                occupied.add(new KeyPool.OccupiedSlot(current, entry.scope()));
                continue;
            }

            if (entry.vanilla() || state.isUserLocked(entry.id())) {
                occupied.add(new KeyPool.OccupiedSlot(current, entry.scope()));
                protectedConflicts++;
                continue;
            }

            KeyCombo replacement = KeyPool.findFreeCombo(
                    entry.defaultCombo(), entry.scope(), occupied, allowModifiers);
            assignments.add(new Assignment(entry.id(), current, replacement));
            state.putManaged(entry.id(), replacement);
            if (!replacement.isUnbound()) {
                occupied.add(new KeyPool.OccupiedSlot(replacement, entry.scope()));
            }
        }

        for (KeyEntry entry : deduped) {
            state.markSeen(entry.id());
        }

        return new ResolutionResult(assignments, protectedConflicts);
    }

    /**
     * Unbinds every currently bound non-vanilla keybind while leaving all vanilla bindings intact.
     */
    public static List<Assignment> unbindNonVanilla(List<KeyEntry> entries, KeybindState state) {
        Map<String, KeyEntry> uniqueById = new LinkedHashMap<>(entries.size());
        for (KeyEntry entry : entries) {
            uniqueById.putIfAbsent(entry.id(), entry);
        }

        List<Assignment> assignments = new ArrayList<>();
        for (KeyEntry entry : uniqueById.values()) {
            state.markSeen(entry.id());
            if (entry.vanilla() || entry.current().isUnbound()) {
                continue;
            }
            assignments.add(new Assignment(entry.id(), entry.current(), KeyCombo.UNBOUND));
            state.markUserLocked(entry.id());
        }
        return assignments;
    }

    private static int priorityRank(KeyEntry entry, KeybindState state) {
        if (entry.vanilla()) return 0;
        if (state.isUserLocked(entry.id())) return 1;
        if (state.isSeen(entry.id())) return 2;
        if (FamousMods.isFamousModKey(entry.id(), entry.category())) return 3;
        return 4;
    }
}
