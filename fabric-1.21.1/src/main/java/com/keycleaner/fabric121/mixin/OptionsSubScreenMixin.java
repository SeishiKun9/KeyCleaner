package com.keycleaner.fabric121.mixin;

import com.keycleaner.fabric121.KeyCleanerFabricClient;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(OptionsSubScreen.class)
public abstract class OptionsSubScreenMixin extends Screen {
    @Unique
    private Button keycleaner$cleanButton;

    protected OptionsSubScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void keycleaner$onInit(CallbackInfo ci) {
        if ((Object) this instanceof KeyBindsScreen screen) {
            this.keycleaner$cleanButton = KeyCleanerFabricClient.createCleanButton(screen, this.width);
            this.addRenderableWidget(this.keycleaner$cleanButton);
        }
    }

    @Inject(method = "repositionElements", at = @At("TAIL"))
    private void keycleaner$onReposition(CallbackInfo ci) {
        if (this.keycleaner$cleanButton != null) {
            this.keycleaner$cleanButton.setX(this.width - 110);
        }
    }
}
