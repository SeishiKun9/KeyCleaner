package com.keycleaner.core;

import java.util.Set;

public final class VanillaKeys {
    // Explicit vanilla KeyMapping IDs so modded keys placed in vanilla categories are never misclassified.
    private static final Set<String> VANILLA_IDS = Set.of(
            "key.forward",
            "key.back",
            "key.left",
            "key.right",
            "key.jump",
            "key.sneak",
            "key.sprint",
            "key.attack",
            "key.use",
            "key.pickItem",
            "key.drop",
            "key.swapOffhand",
            "key.inventory",
            "key.chat",
            "key.command",
            "key.playerlist",
            "key.screenshot",
            "key.togglePerspective",
            "key.smoothCamera",
            "key.fullscreen",
            "key.spectatorOutlines",
            "key.advancements",
            "key.saveToolbarActivator",
            "key.loadToolbarActivator",
            "key.socialInteractions",
            "key.hotbar.1",
            "key.hotbar.2",
            "key.hotbar.3",
            "key.hotbar.4",
            "key.hotbar.5",
            "key.hotbar.6",
            "key.hotbar.7",
            "key.hotbar.8",
            "key.hotbar.9"
    );

    private VanillaKeys() {}

    public static boolean isVanilla(String keyId) {
        return keyId != null && VANILLA_IDS.contains(keyId);
    }
}
