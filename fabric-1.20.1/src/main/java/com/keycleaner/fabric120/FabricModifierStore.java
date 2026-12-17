package com.keycleaner.fabric120;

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

    public static boolean isEmpty() {
        return MODIFIERS.isEmpty();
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

    public static boolean matchesCurrentModifiers(KeyMapping target, Collection<KeyMapping> allOnSameKey) {
        return get(target) == resolveWinningModifier(allOnSameKey);
    }

    private static KeyModifierKind resolveWinningModifier(Collection<KeyMapping> allOnSameKey) {
        boolean hasAlt = false;
        boolean hasCtrl = false;
        boolean hasShift = false;
        for (KeyMapping other : allOnSameKey) {
            KeyModifierKind mod = get(other);
            if (mod == KeyModifierKind.ALT) hasAlt = true;
            else if (mod == KeyModifierKind.CTRL) hasCtrl = true;
            else if (mod == KeyModifierKind.SHIFT) hasShift = true;
        }
        if (hasAlt && Screen.hasAltDown()) return KeyModifierKind.ALT;
        if (hasCtrl && Screen.hasControlDown()) return KeyModifierKind.CTRL;
        if (hasShift && Screen.hasShiftDown()) return KeyModifierKind.SHIFT;
        return KeyModifierKind.NONE;
    }
}
