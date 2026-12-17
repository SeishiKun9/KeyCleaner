package com.keycleaner.fabric;

import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * Activates only the matching MC 1.20.0-1.20.4 or 1.20.5-1.21.x Fabric mixin set inside the universal JAR.
 */
public final class KeyCleanerMixinPlugin implements IMixinConfigPlugin {
    private String mcVersion = "";

    @Override
    public void onLoad(String mixinPackage) {
        this.mcVersion = FabricLoader.getInstance()
                .getModContainer("minecraft")
                .map(c -> c.getMetadata().getVersion().getFriendlyString())
                .orElse("");
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        boolean modern = usesModernOptionsLayout(mcVersion);
        if (mixinClassName.contains(".fabric120.")) {
            return !modern && mcVersion.startsWith("1.20");
        }
        if (mixinClassName.contains(".fabric121.")) {
            return modern;
        }
        return true;
    }

    // Minecraft 1.20.5+ moved OptionsSubScreen/KeyBindsScreen to HeaderAndFooterLayout.
    static boolean usesModernOptionsLayout(String version) {
        if (version == null) {
            return false;
        }
        if (version.startsWith("1.21")) {
            return true;
        }
        return version.startsWith("1.20.5") || version.startsWith("1.20.6");
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
