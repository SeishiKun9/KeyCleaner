package com.keycleaner.forge;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Single Forge @Mod entrypoint for the universal JAR.
 * Dispatches lazily to Forge 1.20.1 (SRG) or Forge 1.21.1 (MojMap).
 */
@Mod("keycleaner")
public final class KeyCleanerForgeBootstrap {
    private static final Logger LOGGER = LoggerFactory.getLogger("KeyCleaner");

    public KeyCleanerForgeBootstrap() {
        if (FMLEnvironment.dist != Dist.CLIENT) {
            return;
        }
        String targetClass = hasClass("net.minecraftforge.event.TickEvent$ClientTickEvent$Post")
                ? "com.keycleaner.forge121.KeyCleanerForgeClient"
                : "com.keycleaner.forge120.KeyCleanerForgeClient";
        try {
            Class.forName(targetClass).getMethod("register").invoke(null);
        } catch (ReflectiveOperationException e) {
            LOGGER.error("[KeyCleaner] Failed to initialize Forge client adapter {}", targetClass, e);
        }
    }

    private static boolean hasClass(String name) {
        try {
            Class.forName(name, false, KeyCleanerForgeBootstrap.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException ignored) {
            return false;
        }
    }
}
