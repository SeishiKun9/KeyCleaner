package com.keycleaner.fabric;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Single Fabric entrypoint for the universal JAR.
 * Dispatches lazily to the 1.20.0-1.20.4 or 1.20.5-1.21.x adapter without referencing MC classes directly.
 */
public final class KeyCleanerFabricBootstrap implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("KeyCleaner");

    @Override
    public void onInitializeClient() {
        String mcVersion = FabricLoader.getInstance()
                .getModContainer("minecraft")
                .map(c -> c.getMetadata().getVersion().getFriendlyString())
                .orElse("");

        String targetClass = KeyCleanerMixinPlugin.usesModernOptionsLayout(mcVersion)
                ? "com.keycleaner.fabric121.KeyCleanerFabricClient"
                : "com.keycleaner.fabric120.KeyCleanerFabricClient";

        try {
            Class.forName(targetClass).getMethod("init").invoke(null);
        } catch (ReflectiveOperationException e) {
            LOGGER.error("[KeyCleaner] Failed to initialize Fabric adapter {} for Minecraft {}", targetClass, mcVersion, e);
        }
    }
}
