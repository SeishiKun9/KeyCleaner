package com.keycleaner.fabric120.mixin;

import com.keycleaner.core.KeyModifierKind;
import com.keycleaner.fabric120.FabricModifierStore;
import com.keycleaner.fabric120.KeyCleanerFabricClient;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Mixin(KeyMapping.class)
public abstract class KeyMappingMixin {
    @Shadow @Final private static Map<String, KeyMapping> ALL;
    @Shadow private InputConstants.Key key;

    @Unique
    private static List<KeyMapping> keycleaner$mappingsOnKey(InputConstants.Key targetKey) {
        List<KeyMapping> matches = new ArrayList<>(2);
        for (KeyMapping mapping : ALL.values()) {
            if (targetKey.equals(((KeyMappingAccessor) mapping).keycleaner$getKey())) {
                matches.add(mapping);
            }
        }
        return matches;
    }

    @Unique
    private static boolean keycleaner$hasModifiedMapping(List<KeyMapping> mappings) {
        if (FabricModifierStore.hasExternalModifierHandler()) {
            return false;
        }
        for (KeyMapping mapping : mappings) {
            if (FabricModifierStore.get(mapping) != KeyModifierKind.NONE) {
                return true;
            }
        }
        return false;
    }

    @Inject(method = "click", at = @At("HEAD"), cancellable = true)
    private static void keycleaner$onClick(InputConstants.Key key, CallbackInfo ci) {
        if (FabricModifierStore.hasExternalModifierHandler()
                || FabricModifierStore.isEmpty()
                || key == null
                || key.equals(InputConstants.UNKNOWN)) {
            return;
        }
        List<KeyMapping> onKey = keycleaner$mappingsOnKey(key);
        if (!keycleaner$hasModifiedMapping(onKey)) {
            return;
        }
        for (KeyMapping mapping : onKey) {
            if (FabricModifierStore.matchesCurrentModifiers(mapping, onKey)) {
                KeyMappingAccessor acc = (KeyMappingAccessor) mapping;
                acc.keycleaner$setClickCount(acc.keycleaner$getClickCount() + 1);
            }
        }
        ci.cancel();
    }

    @Inject(method = "set", at = @At("HEAD"), cancellable = true)
    private static void keycleaner$onSet(InputConstants.Key key, boolean down, CallbackInfo ci) {
        if (FabricModifierStore.hasExternalModifierHandler()
                || FabricModifierStore.isEmpty()
                || key == null
                || key.equals(InputConstants.UNKNOWN)) {
            return;
        }
        List<KeyMapping> onKey = keycleaner$mappingsOnKey(key);
        if (!keycleaner$hasModifiedMapping(onKey)) {
            return;
        }
        for (KeyMapping mapping : onKey) {
            if (!down) {
                mapping.setDown(false);
            } else if (FabricModifierStore.matchesCurrentModifiers(mapping, onKey)) {
                mapping.setDown(true);
            }
        }
        ci.cancel();
    }

    @Inject(method = "matches", at = @At("RETURN"), cancellable = true)
    private void keycleaner$onMatches(int keyCode, int scanCode, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue()
                || FabricModifierStore.hasExternalModifierHandler()
                || FabricModifierStore.isEmpty()
                || this.key == null
                || this.key.equals(InputConstants.UNKNOWN)) {
            return;
        }
        List<KeyMapping> onKey = keycleaner$mappingsOnKey(this.key);
        if (!keycleaner$hasModifiedMapping(onKey)) {
            return;
        }
        KeyMapping self = (KeyMapping) (Object) this;
        if (!FabricModifierStore.matchesCurrentModifiers(self, onKey)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "getTranslatedKeyMessage", at = @At("RETURN"), cancellable = true)
    private void keycleaner$onTranslatedKeyMessage(CallbackInfoReturnable<Component> cir) {
        if (FabricModifierStore.hasExternalModifierHandler()) {
            return;
        }
        KeyMapping self = (KeyMapping) (Object) this;
        KeyModifierKind modifier = FabricModifierStore.get(self);
        if (modifier != KeyModifierKind.NONE) {
            cir.setReturnValue(Component.literal(modifier.displayPrefix()).append(cir.getReturnValue()));
        }
    }

    @Inject(method = "isDefault", at = @At("RETURN"), cancellable = true)
    private void keycleaner$onIsDefault(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() || FabricModifierStore.hasExternalModifierHandler()) {
            return;
        }
        KeyMapping self = (KeyMapping) (Object) this;
        if (FabricModifierStore.get(self) != KeyModifierKind.NONE) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "same", at = @At("RETURN"), cancellable = true)
    private void keycleaner$onSame(KeyMapping other, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() || FabricModifierStore.hasExternalModifierHandler()) {
            return;
        }
        KeyMapping self = (KeyMapping) (Object) this;
        if (FabricModifierStore.get(self) != FabricModifierStore.get(other)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "setKey", at = @At("TAIL"))
    private void keycleaner$onSetKey(InputConstants.Key newKey, CallbackInfo ci) {
        if (FabricModifierStore.isApplyingBatch() || !KeyCleanerFabricClient.isInitialized()) {
            return;
        }
        KeyMapping self = (KeyMapping) (Object) this;
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.screen != null) {
            KeyCleanerFabricClient.onManualRebind(self, newKey);
        } else {
            FabricModifierStore.clear(self.getName());
        }
    }
}
