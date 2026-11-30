package com.keycleaner.fabric121;

import com.keycleaner.core.KeyModifierKind;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;

import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class FabricModifierStore {
    private static final Map<String, KeyModifierKind> MODIFIERS = new ConcurrentHashMap<>();
    private static volatile boolean applyingBatch = false;
    private static volatile boolean externalModifierHandler = false;

    private FabricModifierStore() {}

    public static boolean hasExternalModifierHandler() {
        return externalModifierHandler;
    }

    public static void setExternalModifierHandler(boolean value) {
        externalModifierHandler = value;
    }

    public static KeyModifierKind get(KeyMapping mapping) {
        return get(mapping.getName());
    }

    public static KeyModifierKind get(String keyId) {
        return MODIFIERS.getOrDefault(keyId, KeyModifierKind.NONE);
    }

    public static void set(String keyId, KeyModifierKind modifier) {
        if (modifier == null || modifier == KeyModifierKind.NONE) {
            MODIFIERS.remove(keyId);
        } else {
            MODIFIERS.put(keyId, modifier);
        }
    }

    public static void clear(String keyId) {
        MODIFIERS.remove(keyId);
    }

    public static boolean isApplyingBatch() {
        return applyingBatch;
    }

    public static void setApplyingBatch(boolean value) {
        applyingBatch = value;
    }

    public static boolean isModifierHeld(KeyModifierKind modifier) {
        return switch (modifier) {
            case ALT -> Screen.hasAltDown();
            case CTRL -> Screen.hasControlDown();
            case SHIFT -> Screen.hasShiftDown();
            case NONE -> true;
        };
    }

    public static boolean matchesCurrentModifiers(KeyMapping target, Collection<KeyMapping> allOnSameKey) {
        KeyModifierKind required = get(target);
        if (required != KeyModifierKind.NONE) {
            return isModifierHeld(required);
        }
        for (KeyMapping other : allOnSameKey) {
            KeyModifierKind otherMod = get(other);
            if (otherMod != KeyModifierKind.NONE && isModifierHeld(otherMod)) {
                return false;
            }
        }
        return true;
    }
}
