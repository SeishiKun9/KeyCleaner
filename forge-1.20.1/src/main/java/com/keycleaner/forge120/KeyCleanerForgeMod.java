package com.keycleaner.forge120;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;

@Mod("keycleaner")
public final class KeyCleanerForgeMod {
    public KeyCleanerForgeMod() {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            KeyCleanerForgeClient.register();
        }
    }
}
