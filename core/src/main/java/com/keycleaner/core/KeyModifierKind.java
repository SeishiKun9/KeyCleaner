package com.keycleaner.core;

import java.util.Locale;

public enum KeyModifierKind {
    NONE(""),
    ALT("Alt + "),
    CTRL("Ctrl + "),
    SHIFT("Shift + ");

    private final String displayPrefix;

    KeyModifierKind(String displayPrefix) {
        this.displayPrefix = displayPrefix;
    }

    public String displayPrefix() {
        return displayPrefix;
    }

    public static KeyModifierKind fromName(String value) {
        if (value == null) {
            return NONE;
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return NONE;
        }
    }
}
