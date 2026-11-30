package com.keycleaner.core;

public enum ConflictScope {
    UNIVERSAL,
    IN_GAME,
    GUI;

    public boolean conflictsWith(ConflictScope other) {
        return this == UNIVERSAL || other == UNIVERSAL || this == other;
    }
}
