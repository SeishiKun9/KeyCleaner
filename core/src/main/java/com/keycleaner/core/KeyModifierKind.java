package com.keycleaner.core;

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
            return valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ignored) {
            return NONE;
        }
    }
}
