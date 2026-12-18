package com.keycleaner.fabric121;

import com.keycleaner.core.ConflictResolver;
import com.keycleaner.core.ConflictScope;
import com.keycleaner.core.FamousMods;
import com.keycleaner.core.KeyCleanerService;
import com.keycleaner.core.KeyCombo;
import com.keycleaner.core.KeyEntry;
import com.keycleaner.core.KeyModifierKind;
import com.keycleaner.core.KeybindPlatform;
import com.keycleaner.core.KeybindState;
import com.keycleaner.core.ProfileKey;
import com.keycleaner.core.VanillaKeys;
import com.keycleaner.fabric121.mixin.KeyMappingAccessor;
import com.keycleaner.fabric121.mixin.OptionsSubScreenAccessor;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

public final class KeyCleanerFabricClient implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("KeyCleaner");
    private static final AtomicBoolean STARTUP_DONE = new AtomicBoolean(false);
    private static volatile boolean initialized = false;
    private static Component pendingButtonLabel = null;
    private static String activeProfileId = ProfileKey.GLOBAL;
    private static boolean inWorld = false;
    private static boolean wasOnKeyBindsScreen = false;
    private static final KeybindPlatform PLATFORM = new FabricPlatform();

    @Override
    public void onInitializeClient() {
        FabricLoader loader = FabricLoader.getInstance();
        boolean hasAmecs = loader.isModLoaded("amecsapi") || loader.isModLoaded("amecs");
        FabricModifierStore.setExternalModifierHandler(hasAmecs);
        LOGGER.info("[KeyCleaner] Loaded (Fabric 1.21.x)");
    }

    public static void onClientTick(Minecraft mc) {
        if (mc.options == null || mc.options.keyMappings == null) {
            return;
        }
        if (STARTUP_DONE.compareAndSet(false, true)) {
            hydrateStoredModifiers(mc);
            initialized = true;
            KeyCleanerService.runOnStartup(PLATFORM);
        }
        if (!initialized) {
            return;
        }
        handleTickTransitions(mc);
    }

    private static void handleTickTransitions(Minecraft mc) {
        boolean nowOnKeyBinds = mc.screen instanceof KeyBindsScreen;
        if (wasOnKeyBindsScreen && !nowOnKeyBinds) {
            KeyCleanerService.syncCurrentProfile(PLATFORM, activeProfileId);
        }
        wasOnKeyBindsScreen = nowOnKeyBinds;

        boolean nowInWorld = mc.level != null;
        if (nowInWorld) {
            String targetProfile = resolveCurrentProfileId(mc);
            if (!inWorld) {
                activeProfileId = targetProfile;
                inWorld = true;
                KeyCleanerService.onEnterProfile(PLATFORM, targetProfile);
            } else if (!targetProfile.equals(activeProfileId)) {
                KeyCleanerService.onLeaveProfile(PLATFORM, activeProfileId);
                activeProfileId = targetProfile;
                KeyCleanerService.onEnterProfile(PLATFORM, targetProfile);
            }
        } else if (inWorld) {
            KeyCleanerService.onLeaveProfile(PLATFORM, activeProfileId);
            inWorld = false;
            activeProfileId = ProfileKey.GLOBAL;
        }
    }

    private static String resolveCurrentProfileId(Minecraft mc) {
        if (mc.level == null) {
            return ProfileKey.GLOBAL;
        }
        IntegratedServer singleplayer = mc.getSingleplayerServer();
        if (singleplayer != null) {
            Path root = singleplayer.getWorldPath(LevelResource.ROOT).normalize();
            Path folder = root.getFileName();
            String worldId = folder != null ? folder.toString() : singleplayer.getWorldData().getLevelName();
            return ProfileKey.forWorld(worldId);
        }
        ServerData server = mc.getCurrentServer();
        if (server != null) {
            return ProfileKey.forServer(server.ip, server.type() == ServerData.Type.LAN, server.name);
        }
        ClientPacketListener connection = mc.getConnection();
        if (connection != null) {
            SocketAddress remote = connection.getConnection().getRemoteAddress();
            if (remote instanceof InetSocketAddress inet) {
                return ProfileKey.forServer(inet.getHostString() + ":" + inet.getPort(), false, null);
            }
            if (remote != null) {
                return ProfileKey.forServer(remote.toString(), false, null);
            }
        }
        return ProfileKey.GLOBAL;
    }

    public static Button createCleanButton(KeyBindsScreen screen, int screenWidth) {
        Component label = pendingButtonLabel != null
                ? pendingButtonLabel
                : Component.translatable("keycleaner.button.clean");
        pendingButtonLabel = null;

        return Button.builder(label, btn -> {
            var result = KeyCleanerService.runManually(PLATFORM, activeProfileId);
            int count = result.assignments().size();
            Component feedback = count > 0
                    ? Component.translatable("keycleaner.button.cleaned", count)
                    : Component.translatable("keycleaner.button.no_conflicts");
            Minecraft mc = Minecraft.getInstance();
            if (screen.getClass() == KeyBindsScreen.class) {
                pendingButtonLabel = feedback;
                Screen parent = ((OptionsSubScreenAccessor) screen).keycleaner$getLastScreen();
                mc.setScreen(new KeyBindsScreen(parent, mc.options));
            } else {
                pendingButtonLabel = feedback;
                btn.setMessage(feedback);
                screen.resize(mc, screen.width, screen.height);
                pendingButtonLabel = null;
            }
        }).bounds(screenWidth - 110, 6, 104, 20).build();
    }

    public static boolean isInitialized() {
        return initialized;
    }

    public static boolean tryRunClientCommand(String rawCommand) {
        if (rawCommand == null) {
            return false;
        }
        String trimmed = rawCommand.trim();
        if (trimmed.startsWith("/")) {
            trimmed = trimmed.substring(1).trim();
        }
        String normalized = trimmed.replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        if (!"keycleaner unbind".equals(normalized)) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.options == null || mc.options.keyMappings == null) {
            return false;
        }
        int count = KeyCleanerService.unbindNonVanilla(PLATFORM, activeProfileId);
        if (mc.player != null) {
            Component msg = count > 0
                    ? Component.translatable("keycleaner.command.unbound", count)
                    : Component.translatable("keycleaner.command.already_unbound");
            mc.player.sendSystemMessage(msg);
        }
        return true;
    }

    public static void onManualRebind(KeyMapping mapping, InputConstants.Key newKey) {
        FabricModifierStore.clear(mapping.getName());
        KeybindState state = KeyCleanerService.loadStateSafe(PLATFORM);
        boolean changed = false;
        if (!VanillaKeys.isVanilla(mapping.getName())) {
            boolean resetToDefault = newKey != null && newKey.equals(mapping.getDefaultKey());
            changed = resetToDefault
                    ? state.clearTrackingForReset(mapping.getName())
                    : state.markUserLocked(mapping.getName());
        }
        if (state.putProfileBinding(activeProfileId, mapping.getName(), toCombo(newKey, KeyModifierKind.NONE))) {
            changed = true;
        }
        if (!changed) {
            return;
        }
        state.setLastProfile(activeProfileId);
        try {
            state.save(PLATFORM.getConfigDir());
        } catch (IOException e) {
            LOGGER.warn("[KeyCleaner] Failed to persist manual rebind state", e);
        }
    }

    private static void hydrateStoredModifiers(Minecraft client) {
        if (FabricModifierStore.hasExternalModifierHandler()) {
            return;
        }
        KeybindState state = KeyCleanerService.loadStateSafe(PLATFORM);
        String startupProfile = state.getLastProfile();
        Map<String, KeyCombo> saved = state.hasProfile(startupProfile)
                ? state.getProfileBindings(startupProfile)
                : (state.hasProfile(ProfileKey.GLOBAL)
                        ? state.getProfileBindings(ProfileKey.GLOBAL)
                        : state.allManagedCombos());
        if (saved.isEmpty()) {
            return;
        }
        for (KeyMapping mapping : client.options.keyMappings) {
            KeyCombo combo = saved.get(mapping.getName());
            if (combo == null || combo.modifier() == KeyModifierKind.NONE) {
                continue;
            }
            InputConstants.Key actualKey = ((KeyMappingAccessor) mapping).keycleaner$getKey();
            KeyCombo actualBase = toCombo(actualKey, KeyModifierKind.NONE);
            if (actualBase.type() == combo.type() && actualBase.keyCode() == combo.keyCode()) {
                FabricModifierStore.set(mapping.getName(), combo.modifier());
            }
        }
    }

    private static KeyCombo toCombo(InputConstants.Key key, KeyModifierKind modifier) {
        if (key == null || key.equals(InputConstants.UNKNOWN)) {
            return KeyCombo.UNBOUND;
        }
        return switch (key.getType()) {
            case MOUSE -> KeyCombo.mouse(key.getValue(), modifier);
            case SCANCODE -> KeyCombo.scancode(key.getValue(), modifier);
            case KEYSYM -> KeyCombo.keyboard(key.getValue(), modifier);
        };
    }

    private static InputConstants.Key toInputKey(KeyCombo combo) {
        if (combo == null || combo.isUnbound()) {
            return InputConstants.UNKNOWN;
        }
        return switch (combo.type()) {
            case MOUSE -> InputConstants.Type.MOUSE.getOrCreate(combo.keyCode());
            case SCANCODE -> InputConstants.Type.SCANCODE.getOrCreate(combo.keyCode());
            case KEYSYM -> InputConstants.Type.KEYSYM.getOrCreate(combo.keyCode());
        };
    }

    private static final class FabricPlatform implements KeybindPlatform {
        @Override
        public boolean supportsModifierCombos() {
            return !FabricModifierStore.hasExternalModifierHandler();
        }

        @Override
        public List<KeyEntry> readAllBindings() {
            Minecraft mc = Minecraft.getInstance();
            KeyMapping[] mappings = mc.options.keyMappings;
            List<KeyEntry> entries = new ArrayList<>(mappings.length);
            for (KeyMapping mapping : mappings) {
                InputConstants.Key currentKey = ((KeyMappingAccessor) mapping).keycleaner$getKey();
                KeyCombo current = toCombo(currentKey, FabricModifierStore.get(mapping));
                KeyCombo def = toCombo(mapping.getDefaultKey(), KeyModifierKind.NONE);
                entries.add(new KeyEntry(
                        mapping.getName(),
                        mapping.getCategory(),
                        current,
                        def,
                        FamousMods.isFamousGuiKey(mapping.getName()) ? ConflictScope.GUI : ConflictScope.UNIVERSAL,
                        VanillaKeys.isVanilla(mapping.getName())
                ));
            }
            return entries;
        }

        @Override
        public void applyAssignments(List<ConflictResolver.Assignment> assignments) {
            Minecraft mc = Minecraft.getInstance();
            Map<String, KeyCombo> targetById = new HashMap<>(assignments.size());
            for (ConflictResolver.Assignment assignment : assignments) {
                targetById.put(assignment.keyId(), assignment.assigned());
            }

            FabricModifierStore.setApplyingBatch(true);
            try {
                for (KeyMapping mapping : mc.options.keyMappings) {
                    KeyCombo target = targetById.get(mapping.getName());
                    if (target == null) {
                        continue;
                    }
                    mapping.setKey(toInputKey(target));
                    FabricModifierStore.set(mapping.getName(), target.modifier());
                }
                KeyMapping.resetMapping();
                mc.options.save();
            } finally {
                FabricModifierStore.setApplyingBatch(false);
            }
        }

        @Override
        public void saveOptions() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.options != null) {
                mc.options.save();
            }
        }

        @Override
        public Path getConfigDir() {
            return FabricLoader.getInstance().getConfigDir();
        }

        @Override
        public void logInfo(String message) {
            LOGGER.info(message);
        }

        @Override
        public void logWarn(String message, Throwable error) {
            LOGGER.warn(message, error);
        }
    }
}
