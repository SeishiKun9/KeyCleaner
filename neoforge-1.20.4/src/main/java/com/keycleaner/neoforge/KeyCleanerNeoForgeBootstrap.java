package com.keycleaner.neoforge;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Single NeoForge @Mod entrypoint for the universal JAR.
 * Dispatches lazily to NeoForge 1.20.4 or NeoForge 1.21.1.
 */
@Mod("keycleaner")
public final class KeyCleanerNeoForgeBootstrap {
    private static final Logger LOGGER = LoggerFactory.getLogger("KeyCleaner");

    public KeyCleanerNeoForgeBootstrap() {
        if (FMLEnvironment.dist != Dist.CLIENT) {
            return;
        }
        String targetClass = hasClass("net.neoforged.neoforge.client.event.ClientTickEvent$Post")
                ? "com.keycleaner.neoforge121.KeyCleanerNeoForgeClient"
                : "com.keycleaner.neoforge120.KeyCleanerNeoForgeClient";
        try {
            Class.forName(targetClass).getMethod("register").invoke(null);
        } catch (ReflectiveOperationException e) {
            LOGGER.error("[KeyCleaner] Failed to initialize NeoForge client adapter {}", targetClass, e);
        }
    }

    private static boolean hasClass(String name) {
        try {
            Class.forName(name, false, KeyCleanerNeoForgeBootstrap.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException ignored) {
            return false;
        }
    }
}
