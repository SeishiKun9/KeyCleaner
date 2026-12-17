package com.keycleaner.core;

import java.util.List;
import java.util.Locale;

/**
 * Recognizes widely used Minecraft mods so KeyCleaner preserves their familiar
 * default keybinds over obscure collisions and respects GUI-only scopes on Fabric.
 */
public final class FamousMods {
    private static final List<String> FAMOUS_GUI_KEY_PREFIXES = List.of(
            "key.jei.",
            "key.rei.",
            "key.roughlyenoughitems.",
            "key.emi.",
            "key.mousetweaks."
    );

    private static final List<String> FAMOUS_MOD_TOKENS = List.of(
            "jei",
            "rei",
            "roughlyenoughitems",
            "emi",
            "journeymap",
            "xaero",
            "curios",
            "trinkets",
            "litematica",
            "tweakeroo",
            "minihud",
            "waystones",
            "jade",
            "wthit",
            "ae2",
            "appliedenergistics2",
            "mekanism",
            "controlling",
            "iris",
            "sodium",
            "voicechat",
            "plasmovoice",
            "replaymod",
            "mousetweaks",
            "ftbchunks",
            "ftbultimine",
            "sophisticatedbackpacks",
            "freecam",
            "zoomify",
            "origins",
            "carryon",
            "ars_nouveau",
            "botania",
            "farmersdelight",
            "corpse"
    );

    private FamousMods() {}

    public static boolean isFamousGuiKey(String keyId) {
        if (keyId == null) {
            return false;
        }
        String lower = keyId.toLowerCase(Locale.ROOT);
        for (String prefix : FAMOUS_GUI_KEY_PREFIXES) {
            if (lower.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isFamousModKey(String keyId, String category) {
        String idLower = keyId == null ? "" : keyId.toLowerCase(Locale.ROOT);
        String catLower = category == null ? "" : category.toLowerCase(Locale.ROOT);
        if (isCreateModIdentifier(idLower) || isCreateModIdentifier(catLower)) {
            return true;
        }
        String combined = idLower + " " + catLower;
        for (String token : FAMOUS_MOD_TOKENS) {
            if (containsToken(combined, token)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isCreateModIdentifier(String lower) {
        // Avoid matching unrelated keys like "key.somemod.create_waypoint".
        return lower.equals("create")
                || lower.startsWith("key.create.")
                || lower.startsWith("create.")
                || lower.startsWith("category.create")
                || lower.startsWith("key.categories.create")
                || lower.contains(".create.")
                || lower.contains(":create");
    }

    private static boolean containsToken(String text, String token) {
        int idx = text.indexOf(token);
        while (idx >= 0) {
            boolean startOk = idx == 0 || !Character.isLetterOrDigit(text.charAt(idx - 1));
            int end = idx + token.length();
            boolean endOk = end == text.length() || !Character.isLetterOrDigit(text.charAt(end));
            if (startOk && endOk) {
                return true;
            }
            idx = text.indexOf(token, idx + 1);
        }
        return false;
    }
}
