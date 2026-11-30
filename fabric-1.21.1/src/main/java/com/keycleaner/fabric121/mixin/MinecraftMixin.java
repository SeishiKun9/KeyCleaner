package com.keycleaner.fabric121.mixin;

import com.keycleaner.fabric121.KeyCleanerFabricClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void keycleaner$onTick(CallbackInfo ci) {
        KeyCleanerFabricClient.onClientTick((Minecraft) (Object) this);
    }
}
