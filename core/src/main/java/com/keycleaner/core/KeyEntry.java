package com.keycleaner.core;

import java.util.Objects;

public record KeyEntry(
        String id,
        String category,
        KeyCombo current,
        KeyCombo defaultCombo,
        ConflictScope scope,
        boolean vanilla
) {
    public KeyEntry {
        Objects.requireNonNull(id, "id");
        category = category == null ? "" : category;
        current = current == null ? KeyCombo.UNBOUND : current;
        defaultCombo = defaultCombo == null ? KeyCombo.UNBOUND : defaultCombo;
        scope = scope == null ? ConflictScope.UNIVERSAL : scope;
    }
}
