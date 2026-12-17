package com.keycleaner.neoforge121;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;

@Mod(value = "keycleaner", dist = Dist.CLIENT)
public final class KeyCleanerNeoForgeMod {
    public KeyCleanerNeoForgeMod() {
        KeyCleanerNeoForgeClient.register();
    }
}
