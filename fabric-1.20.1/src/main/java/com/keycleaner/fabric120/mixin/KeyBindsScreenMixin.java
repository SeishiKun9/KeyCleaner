package com.keycleaner.fabric120.mixin;

import com.keycleaner.fabric120.KeyCleanerFabricClient;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.controls.KeyBindsScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyBindsScreen.class)
public abstract class KeyBindsScreenMixin extends Screen {
    protected KeyBindsScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void keycleaner$onInit(CallbackInfo ci) {
        KeyBindsScreen screen = (KeyBindsScreen) (Object) this;
        this.addRenderableWidget(KeyCleanerFabricClient.createCleanButton(screen, this.width));
    }
}
