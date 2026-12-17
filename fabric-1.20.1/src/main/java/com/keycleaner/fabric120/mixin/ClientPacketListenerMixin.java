package com.keycleaner.fabric120.mixin;

import com.keycleaner.fabric120.KeyCleanerFabricClient;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.protocol.game.ClientboundCommandsPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    @Shadow private CommandDispatcher<SharedSuggestionProvider> commands;

    @Inject(method = "handleCommands", at = @At("TAIL"))
    private void keycleaner$onHandleCommands(ClientboundCommandsPacket packet, CallbackInfo ci) {
        if (this.commands != null) {
            this.commands.register(
                    LiteralArgumentBuilder.<SharedSuggestionProvider>literal("keycleaner")
                            .then(LiteralArgumentBuilder.<SharedSuggestionProvider>literal("unbind").executes(ctx -> 1))
            );
        }
    }

    @Inject(method = "sendCommand", at = @At("HEAD"), cancellable = true)
    private void keycleaner$onSendCommand(String command, CallbackInfo ci) {
        if (KeyCleanerFabricClient.tryRunClientCommand(command)) {
            ci.cancel();
        }
    }

    @Inject(method = "sendUnsignedCommand", at = @At("HEAD"), cancellable = true)
    private void keycleaner$onSendUnsignedCommand(String command, CallbackInfoReturnable<Boolean> cir) {
        if (KeyCleanerFabricClient.tryRunClientCommand(command)) {
            cir.setReturnValue(true);
        }
    }
}
