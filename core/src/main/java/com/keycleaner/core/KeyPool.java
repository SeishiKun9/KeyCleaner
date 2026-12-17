package com.keycleaner.core;

import java.util.List;
import java.util.Set;

/**
 * Prioritized GLFW key pool for conflict reassignment.
 * Uses numeric GLFW key codes directly so core stays free of LWJGL/Minecraft dependencies.
 */
public final class KeyPool {
    private static final int[] SINGLE_KEY_CANDIDATES = {
            82, // R
            71, // G
            86, // V
            66, // B
            67, // C
            88, // X
            90, // Z
            72, // H
            74, // J
            75, // K
            76, // L
            77, // M
            78, // N
            79, // O
            80, // P
            85, // U
            89, // Y
            73, // I
            70, // F
            96, // GRAVE_ACCENT (`)
            45, // MINUS (-)
            61, // EQUAL (=)
            91, // LEFT_BRACKET ([)
            93, // RIGHT_BRACKET (])
            59, // SEMICOLON (;)
            39, // APOSTROPHE (')
            44, // COMMA (,)
            46, // PERIOD (.)
            47, // SLASH (/)
            92, // BACKSLASH (\)
            48, // 0
            295, // F6
            296, // F7
            297, // F8
            298, // F9
            299, // F10
            301, // F12
            260, // INSERT
            261, // DELETE
            268, // HOME
            269, // END
            266, // PAGE_UP
            267, // PAGE_DOWN
            320, 321, 322, 323, 324, 325, 326, 327, 328, 329, // KP_0..KP_9
            330, // KP_DECIMAL
            331, // KP_DIVIDE
            332, // KP_MULTIPLY
            333, // KP_SUBTRACT
            334  // KP_ADD
    };

    private static final Set<Integer> MODIFIER_BLOCKED_KEYS = Set.of(
            32,  // SPACE
            65,  // A
            68,  // D
            83,  // S
            87,  // W
            81,  // Q (Ctrl+Q drops full stack)
            96,  // GRAVE_ACCENT (Alt+` OS window switcher on macOS/Linux)
            256, // ESC
            257, // ENTER (Alt+Enter fullscreen)
            258, // TAB (Alt+Tab OS switch)
            259, // BACKSPACE
            260, // INSERT (Ctrl/Shift+Insert copy/paste)
            261, // DELETE (Ctrl/Alt/Shift+Delete)
            280, 281, 282, 283, 284, // Locks / PrintScreen / Pause
            290, 291, 292, 293, 294, 300, // F1-F5 (Alt+F4!), F11
            340, 341, 342, 343, 344, 345, 346, 347, 348 // Modifier & menu keys
    );

    // Avoid standard text-editing shortcuts (Ctrl+C/V/X/Y/Z) in chat/search/signs.
    private static final Set<Integer> CTRL_BLOCKED_KEYS = Set.of(67, 86, 88, 89, 90);

    public record OccupiedSlot(KeyCombo combo, ConflictScope scope) {}

    private KeyPool() {}

    public static KeyCombo findFreeCombo(
            KeyCombo originalDefault,
            ConflictScope scope,
            List<OccupiedSlot> occupied
    ) {
        return findFreeCombo(originalDefault, scope, occupied, true);
    }

    public static KeyCombo findFreeCombo(
            KeyCombo originalDefault,
            ConflictScope scope,
            List<OccupiedSlot> occupied,
            boolean allowModifiers
    ) {
        for (int keyCode : SINGLE_KEY_CANDIDATES) {
            KeyCombo candidate = KeyCombo.keyboard(keyCode, KeyModifierKind.NONE);
            if (isFree(candidate, scope, occupied)) {
                return candidate;
            }
        }

        if (!allowModifiers) {
            return KeyCombo.UNBOUND;
        }

        KeyModifierKind[] modifierOrder = {
                KeyModifierKind.ALT,
                KeyModifierKind.CTRL,
                KeyModifierKind.SHIFT
        };
        for (KeyModifierKind modifier : modifierOrder) {
            if (originalDefault != null
                    && originalDefault.type() == KeyCombo.KeyType.KEYSYM
                    && originalDefault.keyCode() >= 0
                    && isSafeWithModifier(originalDefault.keyCode(), modifier)) {
                KeyCombo memorable = KeyCombo.keyboard(originalDefault.keyCode(), modifier);
                if (isFree(memorable, scope, occupied)) {
                    return memorable;
                }
            }
            for (int keyCode : SINGLE_KEY_CANDIDATES) {
                if (!isSafeWithModifier(keyCode, modifier)) {
                    continue;
                }
                KeyCombo candidate = KeyCombo.keyboard(keyCode, modifier);
                if (isFree(candidate, scope, occupied)) {
                    return candidate;
                }
            }
        }

        return KeyCombo.UNBOUND;
    }

    public static boolean isFree(KeyCombo candidate, ConflictScope scope, List<OccupiedSlot> occupied) {
        for (OccupiedSlot slot : occupied) {
            if (slot.combo().equals(candidate) && slot.scope().conflictsWith(scope)) {
                return false;
            }
        }
        return true;
    }

    private static boolean isSafeWithModifier(int keyCode, KeyModifierKind modifier) {
        if (keyCode < 32 || MODIFIER_BLOCKED_KEYS.contains(keyCode)) {
            return false;
        }
        if (modifier == KeyModifierKind.CTRL && CTRL_BLOCKED_KEYS.contains(keyCode)) {
            return false;
        }
        if (modifier == KeyModifierKind.SHIFT && keyCode >= 48 && keyCode <= 57) {
            return false;
        }
        return true;
    }
}
