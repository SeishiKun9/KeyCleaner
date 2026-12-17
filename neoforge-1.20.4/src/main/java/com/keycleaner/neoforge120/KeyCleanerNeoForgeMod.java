package com.keycleaner.neoforge120;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;

@Mod("keycleaner")
public final class KeyCleanerNeoForgeMod {
    public KeyCleanerNeoForgeMod() {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            KeyCleanerNeoForgeClient.register();
        }
    }
}
