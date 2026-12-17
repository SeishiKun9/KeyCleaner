package com.keycleaner.core;

import java.util.Objects;

public final class KeyCombo {
    public enum KeyType {
        KEYSYM("K"),
        SCANCODE("S"),
        MOUSE("M");

        private final String code;

        KeyType(String code) {
            this.code = code;
        }

        public String code() {
            return code;
        }

        public static KeyType fromCode(String raw) {
            if ("K".equals(raw)) return KEYSYM;
            if ("S".equals(raw)) return SCANCODE;
            if ("M".equals(raw)) return MOUSE;
            return null;
        }
    }

    public static final int UNBOUND_CODE = -1;
    public static final KeyCombo UNBOUND = new KeyCombo(KeyType.KEYSYM, UNBOUND_CODE, KeyModifierKind.NONE);

    private final KeyType type;
    private final int keyCode;
    private final KeyModifierKind modifier;

    public KeyCombo(KeyType type, int keyCode, KeyModifierKind modifier) {
        Objects.requireNonNull(type, "type");
        if (keyCode < 0) {
            this.type = KeyType.KEYSYM;
            this.keyCode = UNBOUND_CODE;
            this.modifier = KeyModifierKind.NONE;
        } else {
            this.type = type;
            this.keyCode = keyCode;
            this.modifier = modifier == null ? KeyModifierKind.NONE : modifier;
        }
    }

    public static KeyCombo keyboard(int keyCode, KeyModifierKind modifier) {
        if (keyCode < 0) {
            return UNBOUND;
        }
        return new KeyCombo(KeyType.KEYSYM, keyCode, modifier);
    }

    public static KeyCombo scancode(int scanCode, KeyModifierKind modifier) {
        if (scanCode < 0) {
            return UNBOUND;
        }
        return new KeyCombo(KeyType.SCANCODE, scanCode, modifier);
    }

    public static KeyCombo mouse(int button, KeyModifierKind modifier) {
        if (button < 0) {
            return UNBOUND;
        }
        return new KeyCombo(KeyType.MOUSE, button, modifier);
    }

    public KeyType type() {
        return type;
    }

    public boolean isMouse() {
        return type == KeyType.MOUSE;
    }

    public int keyCode() {
        return keyCode;
    }

    public KeyModifierKind modifier() {
        return modifier;
    }

    public boolean isUnbound() {
        return keyCode < 0;
    }

    public String serialize() {
        if (isUnbound()) {
            return "UNBOUND";
        }
        return type.code() + ":" + keyCode + ":" + modifier.name();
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
        KeyType parsedType = KeyType.fromCode(parts[0]);
        if (parsedType == null) {
            return null;
        }
        try {
            int code = Integer.parseInt(parts[1]);
            KeyModifierKind mod = KeyModifierKind.fromName(parts[2]);
            return switch (parsedType) {
                case MOUSE -> mouse(code, mod);
                case SCANCODE -> scancode(code, mod);
                case KEYSYM -> keyboard(code, mod);
            };
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof KeyCombo other)) return false;
        return type == other.type && keyCode == other.keyCode && modifier == other.modifier;
    }

    @Override
    public int hashCode() {
        return Objects.hash(type, keyCode, modifier);
    }

    @Override
    public String toString() {
        return serialize();
    }
}
