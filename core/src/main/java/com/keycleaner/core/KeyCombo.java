package com.keycleaner.core;

import java.util.Objects;

public final class KeyCombo {
    public static final int UNBOUND_CODE = -1;
    public static final KeyCombo UNBOUND = new KeyCombo(false, UNBOUND_CODE, KeyModifierKind.NONE);

    private final boolean mouse;
    private final int keyCode;
    private final KeyModifierKind modifier;

    public KeyCombo(boolean mouse, int keyCode, KeyModifierKind modifier) {
        this.mouse = mouse;
        this.keyCode = keyCode;
        this.modifier = modifier == null ? KeyModifierKind.NONE : modifier;
    }

    public static KeyCombo keyboard(int keyCode, KeyModifierKind modifier) {
        if (keyCode < 0) {
            return UNBOUND;
        }
        return new KeyCombo(false, keyCode, modifier);
    }

    public static KeyCombo mouse(int button, KeyModifierKind modifier) {
        if (button < 0) {
            return UNBOUND;
        }
        return new KeyCombo(true, button, modifier);
    }

    public boolean isMouse() {
        return mouse;
    }

    public int keyCode() {
        return keyCode;
    }

    public KeyModifierKind modifier() {
        return modifier;
    }

    public boolean isUnbound() {
        return !mouse && keyCode < 0;
    }

    public String serialize() {
        if (isUnbound()) {
            return "UNBOUND";
        }
        return (mouse ? "M:" : "K:") + keyCode + ":" + modifier.name();
    }

    public static KeyCombo parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if ("UNBOUND".equals(trimmed)) {
            return UNBOUND;
        }
        String[] parts = trimmed.split(":");
        if (parts.length != 3) {
            return null;
        }
        boolean isMouse;
        if ("M".equals(parts[0])) {
            isMouse = true;
        } else if ("K".equals(parts[0])) {
            isMouse = false;
        } else {
            return null;
        }
        try {
            int code = Integer.parseInt(parts[1]);
            KeyModifierKind mod = KeyModifierKind.fromName(parts[2]);
            return isMouse ? mouse(code, mod) : keyboard(code, mod);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof KeyCombo other)) return false;
        return mouse == other.mouse && keyCode == other.keyCode && modifier == other.modifier;
    }

    @Override
    public int hashCode() {
        return Objects.hash(mouse, keyCode, modifier);
    }

    @Override
    public String toString() {
        return serialize();
    }
}
